package com.practice.springbootserver.service;

import cn.dev33.satoken.stp.StpUtil;
import com.practice.springbootserver.common.BusinessException;
import com.practice.springbootserver.dto.MenuExportVO;
import com.practice.springbootserver.dto.MenuImportRequest;
import com.practice.springbootserver.dto.MenuImportResultVO;
import com.practice.springbootserver.dto.MenuRowVO;
import com.practice.springbootserver.dto.MenuSaveRequest;
import com.practice.springbootserver.dto.MenuVO;
import com.practice.springbootserver.dto.PageVO;
import com.practice.springbootserver.entity.SysMenu;
import com.practice.springbootserver.repository.SysMenuRepository;
import com.practice.springbootserver.repository.SysRoleMenuRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 菜单管理（需 system:menu 权限；角色分配权限时也需要读取菜单树 system:role）
 * 菜单分为目录（不授权）与页面（权限标识由访问路径自动生成）；
 * 页面的查看/操作权限统一存放在页面自身的 permissions 列表中，不再使用按钮子节点。
 */
@Service
@RequiredArgsConstructor
public class SystemMenuService {

    /** 页面支持的操作权限编码（查看由页面基础权限承担） */
    public static final List<String> ACTION_ORDER = List.of("add", "edit", "delete");
    public static final Map<String, String> ACTION_LABELS = Map.of(
            "add", "新增",
            "edit", "编辑",
            "delete", "删除"
    );

    private static final DateTimeFormatter EXPORT_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String UUID_PATTERN = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$";

    private final SysMenuRepository menuRepository;
    private final SysRoleMenuRepository roleMenuRepository;
    private final RbacService rbacService;

    /**
     * 菜单管理分页列表：扁平行（不组装 children），支持按名称/路由名/路径/权限标识搜索；
     * paged=false 时忽略 page/size 返回全部匹配项。
     */
    @Transactional(readOnly = true)
    public PageVO<MenuRowVO> list(String keyword, int page, int size, boolean paged) {
        StpUtil.checkPermission("system:menu");
        List<SysMenu> all = menuRepository.findAllByOrderBySortAscCreatedAtAscIdAsc().stream()
                .filter(menu -> !SysMenu.TYPE_BUTTON.equals(menu.getMenuType()))
                .toList();
        Map<String, String> titleById = all.stream()
                .collect(Collectors.toMap(SysMenu::getId, SysMenu::getTitle));
        String kw = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        List<SysMenu> matched = kw.isEmpty() ? all : all.stream()
                .filter(menu -> containsIgnoreCase(menu.getTitle(), kw)
                        || containsIgnoreCase(menu.getName(), kw)
                        || containsIgnoreCase(menu.getPath(), kw)
                        || containsIgnoreCase(menu.getPermission(), kw))
                .toList();
        List<SysMenu> content;
        if (paged) {
            int pageIndex = Math.max(page, 1) - 1;
            int pageSize = Math.min(Math.max(size, 1), 100);
            int from = (int) Math.min((long) pageIndex * pageSize, matched.size());
            int to = Math.min(from + pageSize, matched.size());
            content = matched.subList(from, to);
        } else {
            content = matched;
        }
        List<MenuRowVO> rows = content.stream()
                .map(menu -> MenuRowVO.from(menu,
                        menu.getParentId() == null ? null : titleById.get(menu.getParentId())))
                .toList();
        return new PageVO<>(matched.size(), rows);
    }

    private static boolean containsIgnoreCase(String value, String lowerKeyword) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerKeyword);
    }

    @Transactional(readOnly = true)
    public List<MenuVO> tree() {
        StpUtil.checkPermissionOr("system:menu", "system:role");
        List<SysMenu> all = menuRepository.findAllByOrderBySortAscCreatedAtAscIdAsc().stream()
                .filter(menu -> !SysMenu.TYPE_BUTTON.equals(menu.getMenuType()))
                .toList();
        Map<String, List<SysMenu>> byParent = all.stream()
                .filter(menu -> menu.getParentId() != null)
                .collect(Collectors.groupingBy(SysMenu::getParentId));
        return all.stream()
                .filter(menu -> menu.getParentId() == null)
                .map(menu -> build(menu, byParent))
                .toList();
    }

    /**
     * 当前登录用户可见的菜单树（远程路由用）：仅启用状态的非按钮菜单，按 sort、createdAt、id 升序；
     * 管理员可见全部，普通用户仅见无需权限标识的菜单与已授权限的页面；
     * 子页面全部不可见的目录自动隐藏
     */
    @Transactional(readOnly = true)
    public List<MenuVO> currentUserTree() {
        String userId = String.valueOf(StpUtil.getLoginId());
        List<String> owned = rbacService.getPermissionCodes(userId);
        boolean allPermission = owned.contains(RbacService.ALL_PERMISSION);
        List<SysMenu> visible = menuRepository.findAllByOrderBySortAscCreatedAtAscIdAsc().stream()
                .filter(menu -> Integer.valueOf(1).equals(menu.getStatus()))
                .filter(menu -> !SysMenu.TYPE_BUTTON.equals(menu.getMenuType()))
                .filter(menu -> isMenuVisible(menu, owned, allPermission))
                .toList();
        Set<String> visibleIds = visible.stream().map(SysMenu::getId).collect(Collectors.toSet());
        Map<String, List<SysMenu>> byParent = visible.stream()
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

    private static MenuVO buildVisible(SysMenu menu, Map<String, List<SysMenu>> byParent) {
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
            String base = derivePermission(menu.getPath(), menu.getName());
            menu.setMenuType(SysMenu.TYPE_PAGE);
            menu.setPermission(base);
            menu.setPermissionCodes(buildPermissions(base, request.permissions()));
        } else {
            menu.setMenuType(SysMenu.TYPE_DIR);
            menu.setPermission(null);
            menu.setPermissionCodes(null);
        }
        menuRepository.save(menu);
        return MenuVO.from(menu, childrenVo(menu.getId()));
    }

    @Transactional
    public MenuVO update(String id, MenuSaveRequest request) {
        StpUtil.checkPermission("system:menu:edit");
        if (request == null) {
            throw new BusinessException("参数不能为空");
        }
        SysMenu menu = menuRepository.findById(id).orElseThrow(() -> new BusinessException("菜单不存在"));
        if (SysMenu.TYPE_BUTTON.equals(menu.getMenuType())) {
            throw new BusinessException("旧版操作按钮节点已废弃，请刷新页面后重新编辑所属页面");
        }
        boolean page = !Boolean.FALSE.equals(request.page());
        if (page) {
            List<SysMenu> children = menuRepository.findByParentIdOrderBySortAscCreatedAtAscIdAsc(id);
            if (!children.isEmpty()) {
                throw new BusinessException("该菜单下还有子菜单，不能设为页面；请先移除或调整子菜单");
            }
        }
        applyBase(menu, request, false);
        if (page) {
            String base = derivePermission(menu.getPath(), menu.getName());
            menu.setMenuType(SysMenu.TYPE_PAGE);
            menu.setPermission(base);
            menu.setPermissionCodes(buildPermissions(base, request.permissions()));
        } else {
            menu.setMenuType(SysMenu.TYPE_DIR);
            menu.setPermission(null);
            menu.setPermissionCodes(null);
        }
        menuRepository.save(menu);
        return MenuVO.from(menu, childrenVo(menu.getId()));
    }

    @Transactional
    public void delete(String id) {
        StpUtil.checkPermission("system:menu:delete");
        SysMenu menu = menuRepository.findById(id).orElseThrow(() -> new BusinessException("菜单不存在"));
        if (SysMenu.TYPE_BUTTON.equals(menu.getMenuType())) {
            throw new BusinessException("旧版操作按钮节点已废弃，请刷新页面后重新删除");
        }
        List<SysMenu> children = menuRepository.findByParentIdOrderBySortAscCreatedAtAscIdAsc(id);
        boolean hasMenuChildren = children.stream()
                .anyMatch(child -> !SysMenu.TYPE_BUTTON.equals(child.getMenuType()));
        if (hasMenuChildren) {
            throw new BusinessException("请先删除该菜单下的子菜单");
        }
        // 兼容清理旧数据中可能残留的按钮子节点及其角色关联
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

    /** 导出完整菜单树（页面含 permissions 数组），用于跨环境迁移 */
    @Transactional(readOnly = true)
    public MenuExportVO exportMenus() {
        return new MenuExportVO("2", LocalDateTime.now().format(EXPORT_TIME_FORMAT), tree());
    }

    /**
     * 导入菜单树（幂等合并）：按 ID 优先、其次按路由名称匹配已有菜单，
     * 匹配到则更新，否则新增；不会删除目标环境已有但文件中不存在的菜单。
     * 页面权限按 permissions 数组导入，同时兼容旧版导出文件中挂在页面下的按钮节点。
     */
    @Transactional
    public MenuImportResultVO importMenus(MenuImportRequest request) {
        StpUtil.checkPermissionOr("system:menu:add", "system:menu:edit");
        if (request == null || request.menus() == null || request.menus().isEmpty()) {
            throw new BusinessException("导入内容为空，请选择包含菜单数据的导出文件");
        }
        ImportContext context = new ImportContext();
        importNodes(request.menus(), null, context);
        return new MenuImportResultVO(context.created, context.updated);
    }

    private void importNodes(List<MenuVO> nodes, String parentId, ImportContext context) {
        if (nodes == null) {
            return;
        }
        for (MenuVO node : nodes) {
            if (node == null || SysMenu.TYPE_BUTTON.equals(node.menuType())) {
                continue;
            }
            boolean page = !SysMenu.TYPE_DIR.equals(node.menuType());
            String title = node.title() == null ? "" : node.title().trim();
            if (title.isEmpty() || title.length() > 64) {
                throw new BusinessException("菜单名称不能为空且不超过 64 个字符");
            }
            String name = node.name() == null ? "" : node.name().trim();
            if (!name.matches("^[a-zA-Z][a-zA-Z0-9_-]{1,63}$")) {
                throw new BusinessException("菜单「" + title + "」路由名称不合法");
            }
            if (!context.seenNames.add(name)) {
                throw new BusinessException("导入文件中路由名称重复：" + name);
            }
            String path = trimToNull(node.path());
            if (path != null && !path.startsWith("/")) {
                throw new BusinessException("菜单「" + title + "」访问路径需以 / 开头");
            }
            if (page && path == null) {
                throw new BusinessException("页面菜单「" + title + "」缺少访问路径");
            }

            String wantedId = trimToNull(node.id());
            SysMenu menu = wantedId == null ? null : menuRepository.findById(wantedId).orElse(null);
            if (menu == null) {
                menu = menuRepository.findByName(name).orElse(null);
            }
            boolean creating = menu == null;
            if (creating) {
                menu = new SysMenu();
                if (wantedId != null && wantedId.matches(UUID_PATTERN)) {
                    menu.setId(wantedId);
                }
            } else {
                SysMenu byName = menuRepository.findByName(name).orElse(null);
                if (byName != null && !byName.getId().equals(menu.getId())) {
                    throw new BusinessException("路由名称已存在：" + name);
                }
                // 防止导入层级把菜单挂到自身或子孙菜单下形成环
                SysMenu cursor = parentId == null ? null : menuRepository.findById(parentId).orElse(null);
                int depth = 0;
                while (cursor != null && depth++ < 64) {
                    if (cursor.getId().equals(menu.getId())) {
                        throw new BusinessException("菜单「" + title + "」的上级菜单不能是自身或子孙菜单");
                    }
                    cursor = cursor.getParentId() == null ? null : menuRepository.findById(cursor.getParentId()).orElse(null);
                }
            }

            menu.setParentId(parentId);
            menu.setTitle(title);
            menu.setName(name);
            menu.setPath(path);
            menu.setIcon(trimToNull(node.icon()));
            menu.setSort(node.sort() == null ? 0 : node.sort());
            menu.setStatus(node.status() != null && Integer.valueOf(0).equals(node.status()) ? 0 : 1);
            menu.setMenuType(page ? SysMenu.TYPE_PAGE : SysMenu.TYPE_DIR);
            if (page) {
                List<MenuVO> children = node.children() == null ? List.of() : node.children();
                boolean hasNonButtonChild = children.stream()
                        .anyMatch(child -> child != null && !SysMenu.TYPE_BUTTON.equals(child.menuType()));
                if (hasNonButtonChild) {
                    throw new BusinessException("页面菜单「" + title + "」不能包含子页面或子目录");
                }
                String base = derivePermission(path, name);
                List<String> requested = new ArrayList<>();
                if (node.permissions() != null) {
                    requested.addAll(node.permissions());
                }
                requested.addAll(collectLegacyButtonPermissions(children));
                menu.setPermission(base);
                menu.setPermissionCodes(buildPermissions(base, requested));
            } else {
                menu.setPermission(null);
                menu.setPermissionCodes(null);
            }
            menu = menuRepository.save(menu);

            if (!page) {
                importNodes(node.children(), menu.getId(), context);
            }
            if (creating) {
                context.created++;
            } else {
                context.updated++;
            }
        }
    }

    /** 兼容旧版导出：从挂在页面下的 BUTTON 子节点提取权限 */
    private static List<String> collectLegacyButtonPermissions(List<MenuVO> children) {
        List<String> permissions = new ArrayList<>();
        for (MenuVO child : children) {
            if (child == null || !SysMenu.TYPE_BUTTON.equals(child.menuType())) {
                continue;
            }
            String permission = trimToNull(child.permission());
            if (permission != null) {
                permissions.add(permission);
                continue;
            }
            String name = child.name() == null ? "" : child.name().trim();
            for (String action : ACTION_ORDER) {
                if (name.endsWith("_" + action)) {
                    permissions.add(action);
                    break;
                }
            }
        }
        return permissions;
    }

    private static final class ImportContext {
        private int created;
        private int updated;
        private final Set<String> seenNames = new HashSet<>();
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

        String parentId = request.parentId();
        if (parentId != null && parentId.isBlank()) {
            parentId = null;
        }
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

    /**
     * 规范化页面权限列表：始终包含基础（查看）权限，操作权限按 add/edit/delete 固定顺序排列。
     * 同时兼容传入完整权限标识（system:user:add）或仅传入操作编码（add）。
     */
    public static List<String> buildPermissions(String base, Collection<String> requested) {
        List<String> result = new ArrayList<>();
        if (base == null || base.isBlank()) {
            return result;
        }
        result.add(base);
        Set<String> wanted = new HashSet<>();
        if (requested != null) {
            for (String raw : requested) {
                if (raw == null) {
                    continue;
                }
                String value = raw.trim();
                if (value.isEmpty() || value.equals(base)) {
                    continue;
                }
                if (value.startsWith(base + ":")) {
                    String suffix = value.substring(base.length() + 1);
                    if (ACTION_ORDER.contains(suffix)) {
                        wanted.add(suffix);
                    }
                } else if (ACTION_ORDER.contains(value)) {
                    wanted.add(value);
                }
            }
        }
        for (String action : ACTION_ORDER) {
            if (wanted.contains(action)) {
                result.add(base + ":" + action);
            }
        }
        return result;
    }

    /** 页面已启用的操作权限编码（add/edit/delete） */
    public static List<String> actionsOf(SysMenu menu) {
        List<String> actions = new ArrayList<>();
        if (menu == null) {
            return actions;
        }
        String base = menu.getPermission();
        if (base == null || base.isBlank()) {
            return actions;
        }
        List<String> codes = menu.permissionCodes();
        for (String action : ACTION_ORDER) {
            if (codes.contains(base + ":" + action)) {
                actions.add(action);
            }
        }
        return actions;
    }

    private List<MenuVO> childrenVo(String parentId) {
        return menuRepository.findByParentIdOrderBySortAscCreatedAtAscIdAsc(parentId).stream()
                .map(child -> MenuVO.from(child, List.of()))
                .toList();
    }

    private MenuVO build(SysMenu menu, Map<String, List<SysMenu>> byParent) {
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
