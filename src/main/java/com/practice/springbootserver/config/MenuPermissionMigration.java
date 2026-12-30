package com.practice.springbootserver.config;

import com.practice.springbootserver.entity.SysMenu;
import com.practice.springbootserver.entity.SysRoleMenu;
import com.practice.springbootserver.repository.SysMenuRepository;
import com.practice.springbootserver.repository.SysRoleMenuRepository;
import com.practice.springbootserver.service.SystemMenuService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 旧版权限模型升级：页面下的 BUTTON 操作按钮子节点合并到页面自身的 permissions 数组，
 * 角色原先对按钮的授权合并到所属页面在 sys_role_menu.actions 中，随后删除按钮节点。
 * 已升级过的库不会重复执行。
 */
@Component
@Order(1)
public class MenuPermissionMigration implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(MenuPermissionMigration.class);

    private final SysMenuRepository menuRepository;
    private final SysRoleMenuRepository roleMenuRepository;

    public MenuPermissionMigration(SysMenuRepository menuRepository,
                                   SysRoleMenuRepository roleMenuRepository) {
        this.menuRepository = menuRepository;
        this.roleMenuRepository = roleMenuRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<SysMenu> allMenus = menuRepository.findAll();
        Map<String, SysMenu> menuById = new HashMap<>();
        for (SysMenu menu : allMenus) {
            menuById.put(menu.getId(), menu);
        }

        // 1. 从旧按钮节点收集每个页面启用的操作权限
        Map<String, List<String>> pageActions = new HashMap<>();
        List<SysMenu> legacyButtons = new ArrayList<>();
        for (SysMenu menu : allMenus) {
            if (!SysMenu.TYPE_BUTTON.equals(menu.getMenuType())) {
                continue;
            }
            legacyButtons.add(menu);
            SysMenu parent = menu.getParentId() == null ? null : menuById.get(menu.getParentId());
            String action = actionOf(menu);
            if (parent == null || SysMenu.TYPE_BUTTON.equals(parent.getMenuType()) || action == null) {
                continue;
            }
            List<String> actions = pageActions.computeIfAbsent(parent.getId(), key -> new ArrayList<>());
            if (!actions.contains(action)) {
                actions.add(action);
            }
        }

        // 2. 为页面补齐 permissions 字段（基础权限 + 操作权限）
        boolean changed = false;
        for (SysMenu menu : allMenus) {
            if (SysMenu.TYPE_PAGE.equals(menu.getMenuType())) {
                String base = menu.getPermission();
                if (base != null && !base.isBlank() && menu.permissionCodes().isEmpty()) {
                    menu.setPermissionCodes(SystemMenuService.buildPermissions(
                            base, pageActions.getOrDefault(menu.getId(), List.of())));
                    menuRepository.save(menu);
                    changed = true;
                }
            } else if (SysMenu.TYPE_DIR.equals(menu.getMenuType()) && menu.getPermissions() != null) {
                menu.setPermissions(null);
                menuRepository.save(menu);
                changed = true;
            }
        }

        // 3. 合并按钮上的角色授权到所属页面
        List<SysRoleMenu> allRoleMenus = roleMenuRepository.findAll();
        Map<String, SysRoleMenu> pageRows = new LinkedHashMap<>();
        for (SysRoleMenu row : allRoleMenus) {
            SysMenu menu = menuById.get(row.getMenuId());
            if (menu == null || SysMenu.TYPE_BUTTON.equals(menu.getMenuType())) {
                continue;
            }
            pageRows.putIfAbsent(row.getRoleId() + "|" + row.getMenuId(), row);
        }
        List<SysRoleMenu> obsoleteRows = new ArrayList<>();
        for (SysRoleMenu row : allRoleMenus) {
            SysMenu menu = menuById.get(row.getMenuId());
            if (menu == null || !SysMenu.TYPE_BUTTON.equals(menu.getMenuType())) {
                continue;
            }
            obsoleteRows.add(row);
            SysMenu parent = menu.getParentId() == null ? null : menuById.get(menu.getParentId());
            String action = actionOf(menu);
            if (parent == null || SysMenu.TYPE_BUTTON.equals(parent.getMenuType()) || action == null) {
                continue;
            }
            String key = row.getRoleId() + "|" + parent.getId();
            SysRoleMenu pageRow = pageRows.get(key);
            if (pageRow == null) {
                pageRow = new SysRoleMenu(row.getRoleId(), parent.getId(), action);
                pageRows.put(key, pageRow);
                roleMenuRepository.save(pageRow);
            } else {
                List<String> actions = new ArrayList<>(pageRow.actionList());
                if (!actions.contains(action)) {
                    actions.add(action);
                    List<String> ordered = SystemMenuService.ACTION_ORDER.stream()
                            .filter(actions::contains)
                            .toList();
                    pageRow.setActions(String.join(",", ordered));
                    roleMenuRepository.save(pageRow);
                }
            }
        }
        if (!obsoleteRows.isEmpty()) {
            roleMenuRepository.deleteAll(obsoleteRows);
            roleMenuRepository.flush();
        }

        // 4. 删除旧按钮节点
        if (!legacyButtons.isEmpty()) {
            menuRepository.deleteAll(legacyButtons);
        }
        if (!legacyButtons.isEmpty() || changed) {
            log.info("菜单权限结构迁移完成：已合并 {} 个旧操作按钮节点到页面 permissions，并同步角色授权", legacyButtons.size());
        }
    }

    private static String actionOf(SysMenu button) {
        String name = button.getName() == null ? "" : button.getName();
        String permission = button.getPermission() == null ? "" : button.getPermission();
        for (String action : SystemMenuService.ACTION_ORDER) {
            if (name.endsWith("_" + action) || permission.endsWith(":" + action)) {
                return action;
            }
        }
        return null;
    }
}
