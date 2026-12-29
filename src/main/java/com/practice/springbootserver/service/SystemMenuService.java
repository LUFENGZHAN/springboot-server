package com.practice.springbootserver.service;

import cn.dev33.satoken.stp.StpUtil;
import com.practice.springbootserver.common.BusinessException;
import com.practice.springbootserver.dto.MenuSaveRequest;
import com.practice.springbootserver.dto.MenuVO;
import com.practice.springbootserver.entity.SysMenu;
import com.practice.springbootserver.repository.SysMenuRepository;
import com.practice.springbootserver.repository.SysRoleMenuRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 菜单管理（需 system:menu 权限；角色分配权限时也需要读取菜单树 system:role）
 * 简化模型：菜单分为目录（不授权）、页面（权限标识由访问路径自动生成）、
 * 页面的增/删/改操作以按钮子节点形式由系统自动维护（查 = 页面本身权限，如 system:user）。
 */
@Service
@RequiredArgsConstructor
public class SystemMenuService {

    /** 页面支持的操作权限编码（查/查看由页面自身权限承担） */
    public static final List<String> ACTION_ORDER = List.of("add", "edit", "delete");
    public static final Map<String, String> ACTION_LABELS = Map.of(
            "add", "新增",
            "edit", "编辑",
            "delete", "删除"
    );

    private final SysMenuRepository menuRepository;
    private final SysRoleMenuRepository roleMenuRepository;
    private final RbacService rbacService;

    @Transactional(readOnly = true)
    public List<MenuVO> tree() {
        StpUtil.checkPermissionOr("system:menu", "system:role");
        List<SysMenu> all = menuRepository.findAllByOrderBySortAscIdAsc();
        Map<Long, List<SysMenu>> byParent = all.stream()
                .filter(menu -> menu.getParentId() != null)
                .collect(Collectors.groupingBy(SysMenu::getParentId));
        return all.stream()
                .filter(menu -> menu.getParentId() == null)
                .map(menu -> build(menu, byParent))
                .toList();
    }

    /**
     * 当前登录用户可见的菜单树（远程路由用）：仅启用状态的非按钮菜单，按 sort、id 升序；
     * 管理员可见全部，普通用户仅见无需权限标识的菜单与已授权限的页面；
     * 子页面全部不可见的目录自动隐藏
     */
    @Transactional(readOnly = true)
    public List<MenuVO> currentUserTree() {
        long userId = StpUtil.getLoginIdAsLong();
        List<String> owned = rbacService.getPermissionCodes(userId);
        boolean allPermission = owned.contains(RbacService.ALL_PERMISSION);
        List<SysMenu> visible = menuRepository.findAllByOrderBySortAscIdAsc().stream()
                .filter(menu -> Integer.valueOf(1).equals(menu.getStatus()))
                .filter(menu -> !SysMenu.TYPE_BUTTON.equals(menu.getMenuType()))
                .filter(menu -> isMenuVisible(menu, owned, allPermission))
                .toList();
        Set<Long> visibleIds = visible.stream().map(SysMenu::getId).collect(Collectors.toSet());
        Map<Long, List<SysMenu>> byParent = visible.stream()
                .filter(menu -> menu.getParentId() != null && visibleIds.contains(menu.getParentId()))
                .collect(Collectors.groupingBy(SysMenu::getParentId, LinkedHashMap::new, Collectors.toList()));
        return visible.stream()
                .filter(menu -> menu.getParentId() == null)
                .map(menu -> buildVisible(menu, byParent))
                .filter(Objects::nonNull)
                .toList();
    }

    private static boolean isMenuVisible(SysMenu menu, List<String> owned, boolean allPermission) {
        if (allPermission) {
            return true;
        }
        String permission = menu.getPermission();
        return permission == null || permission.isBlank() || owned.contains(permission);
    }

    private static MenuVO buildVisible(SysMenu menu, Map<Long, List<SysMenu>> byParent) {
        List<MenuVO> children = byParent.getOrDefault(menu.getId(), List.of()).stream()
                .map(child -> buildVisible(child, byParent))
                .filter(Objects::nonNull)
                .toList();
        if (SysMenu.TYPE_DIR.equals(menu.getMenuType()) && children.isEmpty()) {
            return null;
        }
        return MenuVO.from(menu, children);
    }

    @Transactional
    public MenuVO create(MenuSaveRequest request) {
        StpUtil.checkPermission("system:menu:add");
        if (request == null) {
            throw new BusinessException("参数不能为空");
        }
        SysMenu menu = new SysMenu();
        applyBase(menu, request, true);
        boolean page = !Boolean.FALSE.equals(request.page());
        if (page) {
            menu.setMenuType(SysMenu.TYPE_PAGE);
            menu.setPermission(derivePermission(menu.getPath(), menu.getName()));
        } else {
            menu.setMenuType(SysMenu.TYPE_DIR);
            menu.setPermission(null);
        }
        menuRepository.save(menu);
        if (page) {
            syncActions(menu, request.actions());
        }
        return MenuVO.from(menu, childrenVo(menu.getId()));
    }

    @Transactional
    public MenuVO update(Long id, MenuSaveRequest request) {
        StpUtil.checkPermission("system:menu:edit");
        if (request == null) {
            throw new BusinessException("参数不能为空");
        }
        SysMenu menu = menuRepository.findById(id).orElseThrow(() -> new BusinessException("菜单不存在"));
        if (SysMenu.TYPE_BUTTON.equals(menu.getMenuType())) {
            throw new BusinessException("操作按钮由所属页面的增删改查勾选统一维护，请编辑所属页面");
        }
        boolean page = !Boolean.FALSE.equals(request.page());
        if (page) {
            boolean hasNonButtonChildren = menuRepository.findByParentIdOrderBySortAscIdAsc(id).stream()
                    .anyMatch(child -> !SysMenu.TYPE_BUTTON.equals(child.getMenuType()));
            if (hasNonButtonChildren) {
                throw new BusinessException("该菜单下还有子菜单，不能设为页面；请先移除或调整子菜单");
            }
        }
        applyBase(menu, request, false);
        menuRepository.save(menu);
        if (page) {
            menu.setMenuType(SysMenu.TYPE_PAGE);
            menu.setPermission(derivePermission(menu.getPath(), menu.getName()));
            menuRepository.save(menu);
            syncActions(menu, request.actions());
        } else {
            removeButtons(menu.getId());
            menu.setMenuType(SysMenu.TYPE_DIR);
            menu.setPermission(null);
            menuRepository.save(menu);
        }
        return MenuVO.from(menu, childrenVo(menu.getId()));
    }

    @Transactional
    public void delete(Long id) {
        StpUtil.checkPermission("system:menu:delete");
        SysMenu menu = menuRepository.findById(id).orElseThrow(() -> new BusinessException("菜单不存在"));
        if (SysMenu.TYPE_BUTTON.equals(menu.getMenuType())) {
            throw new BusinessException("操作按钮由所属页面的增删改查勾选统一维护，请编辑所属页面");
        }
        List<SysMenu> children = menuRepository.findByParentIdOrderBySortAscIdAsc(id);
        boolean hasNonButtonChildren = children.stream()
                .anyMatch(child -> !SysMenu.TYPE_BUTTON.equals(child.getMenuType()));
        if (hasNonButtonChildren) {
            throw new BusinessException("请先删除该菜单下的子菜单");
        }
        // 页面删除时一并清理其操作按钮与角色关联
        for (SysMenu child : children) {
            roleMenuRepository.deleteByMenuId(child.getId());
        }
        roleMenuRepository.deleteByMenuId(id);
        roleMenuRepository.flush();
        if (!children.isEmpty()) {
            menuRepository.deleteAll(children);
        }
        menuRepository.delete(menu);
    }

    private void applyBase(SysMenu menu, MenuSaveRequest request, boolean creating) {
        String title = request.title() == null ? "" : request.title().trim();
        if (title.isEmpty() || title.length() > 64) {
            throw new BusinessException("菜单名称不能为空且不超过 64 个字符");
        }
        String name = request.name() == null ? "" : request.name().trim();
        if (!name.matches("^[a-zA-Z][a-zA-Z0-9_-]{1,63}$")) {
            throw new BusinessException("路由名称需为 2-64 位字母开头，可包含字母、数字、下划线、横线");
        }
        menuRepository.findByName(name)
                .filter(existing -> creating || !existing.getId().equals(menu.getId()))
                .ifPresent(existing -> {
                    throw new BusinessException("路由名称已存在");
                });

        String path = request.path() == null ? "" : request.path().trim();
        if (!path.isEmpty() && !path.startsWith("/")) {
            throw new BusinessException("访问路径需以 / 开头");
        }

        Long parentId = request.parentId();
        if (parentId != null) {
            if (!creating && parentId.equals(menu.getId())) {
                throw new BusinessException("上级菜单不能选择自身");
            }
            SysMenu parent = menuRepository.findById(parentId)
                    .orElseThrow(() -> new BusinessException("上级菜单不存在"));
            if (SysMenu.TYPE_BUTTON.equals(parent.getMenuType())) {
                throw new BusinessException("操作按钮下不能添加子菜单");
            }
            // 防止把父级移到自己的子孙菜单下形成环
            int depth = 0;
            while (parent != null && depth++ < 64) {
                if (!creating && parent.getId().equals(menu.getId())) {
                    throw new BusinessException("上级菜单不能选择自己的子菜单");
                }
                parent = parent.getParentId() == null ? null : menuRepository.findById(parent.getParentId()).orElse(null);
            }
        }

        menu.setParentId(parentId);
        menu.setTitle(title);
        menu.setName(name);
        menu.setPath(path.isEmpty() ? null : path);
        menu.setIcon(trimToNull(request.icon()));
        menu.setSort(request.sort() == null ? 0 : request.sort());
        menu.setStatus(request.status() != null && Integer.valueOf(0).equals(request.status()) ? 0 : 1);
    }

    /** 根据访问路径自动生成页面权限标识：/system/user -> system:user */
    public static String derivePermission(String path, String name) {
        String source = path != null && !path.isBlank() ? path.trim() : (name == null ? "" : name.trim());
        String permission = source.replaceAll("^/+", "")
                .replaceAll("/+$", "")
                .replace('/', ':')
                .toLowerCase(Locale.ROOT);
        if (permission.isEmpty() || !permission.matches("^[a-z0-9][a-z0-9:_-]{0,126}$")) {
            throw new BusinessException("无法根据访问路径生成权限标识，请检查访问路径（仅支持字母、数字、冒号、下划线和横线）");
        }
        return permission;
    }

    /** 按勾选的增删改查操作同步页面下的按钮子节点 */
    private void syncActions(SysMenu page, List<String> actions) {
        List<String> wanted = new ArrayList<>();
        if (actions != null) {
            for (String action : actions) {
                String trimmed = action == null ? "" : action.trim();
                if (ACTION_ORDER.contains(trimmed) && !wanted.contains(trimmed)) {
                    wanted.add(trimmed);
                }
            }
        }
        List<SysMenu> children = menuRepository.findByParentIdOrderBySortAscIdAsc(page.getId());
        for (String action : ACTION_ORDER) {
            SysMenu existing = children.stream()
                    .filter(child -> SysMenu.TYPE_BUTTON.equals(child.getMenuType()))
                    .filter(child -> matchesAction(child, action))
                    .findFirst()
                    .orElse(null);
            if (wanted.contains(action)) {
                String permission = page.getPermission() + ":" + action;
                if (existing == null) {
                    SysMenu button = new SysMenu();
                    button.setParentId(page.getId());
                    button.setTitle(ACTION_LABELS.get(action));
                    button.setName(uniqueButtonName(page, action));
                    button.setPath(null);
                    button.setIcon(null);
                    button.setPermission(permission);
                    button.setSort(ACTION_ORDER.indexOf(action) + 1);
                    button.setStatus(page.getStatus());
                    button.setMenuType(SysMenu.TYPE_BUTTON);
                    menuRepository.save(button);
                } else {
                    existing.setParentId(page.getId());
                    existing.setTitle(ACTION_LABELS.get(action));
                    existing.setPermission(permission);
                    existing.setSort(ACTION_ORDER.indexOf(action) + 1);
                    existing.setStatus(page.getStatus());
                    existing.setMenuType(SysMenu.TYPE_BUTTON);
                    menuRepository.save(existing);
                }
            } else if (existing != null) {
                roleMenuRepository.deleteByMenuId(existing.getId());
                roleMenuRepository.flush();
                menuRepository.delete(existing);
            }
        }
    }

    private void removeButtons(Long pageId) {
        List<SysMenu> buttons = menuRepository.findByParentIdOrderBySortAscIdAsc(pageId).stream()
                .filter(child -> SysMenu.TYPE_BUTTON.equals(child.getMenuType()))
                .toList();
        if (buttons.isEmpty()) {
            return;
        }
        for (SysMenu button : buttons) {
            roleMenuRepository.deleteByMenuId(button.getId());
        }
        roleMenuRepository.flush();
        menuRepository.deleteAll(buttons);
    }

    private static boolean matchesAction(SysMenu button, String action) {
        boolean byName = button.getName() != null && button.getName().endsWith("_" + action);
        boolean byPermission = button.getPermission() != null && button.getPermission().endsWith(":" + action);
        return byName || byPermission;
    }

    private String uniqueButtonName(SysMenu page, String action) {
        String base = page.getName() + "_" + action;
        String candidate = base;
        int index = 2;
        while (menuRepository.existsByName(candidate)) {
            candidate = base + index++;
        }
        return candidate;
    }

    private List<MenuVO> childrenVo(Long parentId) {
        return menuRepository.findByParentIdOrderBySortAscIdAsc(parentId).stream()
                .map(child -> MenuVO.from(child, List.of()))
                .toList();
    }

    private MenuVO build(SysMenu menu, Map<Long, List<SysMenu>> byParent) {
        List<MenuVO> children = byParent.getOrDefault(menu.getId(), List.of()).stream()
                .map(child -> build(child, byParent))
                .toList();
        return MenuVO.from(menu, children);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
