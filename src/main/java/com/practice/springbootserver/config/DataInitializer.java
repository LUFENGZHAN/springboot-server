package com.practice.springbootserver.config;

import com.practice.springbootserver.entity.SysMenu;
import com.practice.springbootserver.entity.SysRole;
import com.practice.springbootserver.entity.SysRoleMenu;
import com.practice.springbootserver.entity.SysUser;
import com.practice.springbootserver.repository.SysMenuRepository;
import com.practice.springbootserver.repository.SysRoleMenuRepository;
import com.practice.springbootserver.repository.SysRoleRepository;
import com.practice.springbootserver.repository.SysUserRepository;
import com.practice.springbootserver.service.SystemMenuService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 启动初始化：内置角色（admin/user）、基础菜单与权限标识、默认管理员账号。
 * 已有数据不会被覆盖，仅增量补齐缺失项
 */
@Component
@Order(2)
public class DataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final SysUserRepository userRepository;
    private final SysRoleRepository roleRepository;
    private final SysMenuRepository menuRepository;
    private final SysRoleMenuRepository roleMenuRepository;
    private final PasswordEncoder passwordEncoder;
    private final String initUsername;
    private final String initPassword;
    private final String initNickname;

    public DataInitializer(SysUserRepository userRepository,
                           SysRoleRepository roleRepository,
                           SysMenuRepository menuRepository,
                           SysRoleMenuRepository roleMenuRepository,
                           PasswordEncoder passwordEncoder,
                           @Value("${app.init.username:admin}") String initUsername,
                           @Value("${app.init.password:320332369}") String initPassword,
                           @Value("${app.init.nickname:超级管理员}") String initNickname) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.menuRepository = menuRepository;
        this.roleMenuRepository = roleMenuRepository;
        this.passwordEncoder = passwordEncoder;
        this.initUsername = initUsername;
        this.initPassword = initPassword;
        this.initNickname = initNickname;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        normalizeMenuTypes();

        SysRole adminRole = ensureRole("admin", "超级管理员", "内置管理员角色，拥有全部权限");
        SysRole userRole = ensureRole("user", "普通用户", "内置普通用户角色，可访问工作台与个人中心");

        SysMenu home = ensureMenu(null, "工作台", "home", "/home", "home", null, List.of(), 1, SysMenu.TYPE_PAGE);
        SysMenu system = ensureMenu(null, "系统管理", "system", "/system", "setting", null, List.of(), 2, SysMenu.TYPE_DIR);
        SysMenu menu = ensureMenu(system.getId(), "菜单管理", "menu", "/system/menu", "menu", "system:menu",
                SystemMenuService.ACTION_ORDER, 1, SysMenu.TYPE_PAGE);
        SysMenu role = ensureMenu(system.getId(), "角色管理", "role", "/system/role", "role", "system:role",
                SystemMenuService.ACTION_ORDER, 2, SysMenu.TYPE_PAGE);
        SysMenu user = ensureMenu(system.getId(), "用户管理", "user", "/system/user", "user", "system:user",
                SystemMenuService.ACTION_ORDER, 3, SysMenu.TYPE_PAGE);
        SysMenu profile = ensureMenu(null, "个人中心", "profile", "/profile", "user", null, List.of(), 3, SysMenu.TYPE_PAGE);
        // 文件上传页面：权限标识 files，授权后可见可访问，并允许调用 /api/admin/files/upload
        ensureMenu(null, "文件上传", "files", "/files", "upload", "files", List.of(), 3, SysMenu.TYPE_PAGE);

        // 房间管理
        SysMenu room = ensureMenu(null, "房间管理", "room", "/room", "room", null, List.of(), 4, SysMenu.TYPE_DIR);
        ensureMenu(room.getId(), "房间工作台", "roomWorkbench", "/room/workbench", "online",
                "room:workbench", List.of(), 1, SysMenu.TYPE_PAGE);
        ensureMenu(room.getId(), "房间列表", "roomList", "/room/list", "room",
                "room:list", SystemMenuService.ACTION_ORDER, 2, SysMenu.TYPE_PAGE);

        // 配置中心（three.js 场景、模型等配置）
        SysMenu config = ensureMenu(null, "配置中心", "config", "/config", "config", null, List.of(), 5, SysMenu.TYPE_DIR);
        ensureMenu(config.getId(), "配置总览", "configOverview", "/config/overview", "config",
                "config:overview", List.of(), 1, SysMenu.TYPE_PAGE);
        ensureMenu(config.getId(), "模型管理", "modelList", "/config/models", "cube",
                "config:models", SystemMenuService.ACTION_ORDER, 2, SysMenu.TYPE_PAGE);
        ensureMenu(config.getId(), "场景编排", "sceneEditor", "/config/scene", "cube",
                "config:scene", List.of("edit"), 3, SysMenu.TYPE_PAGE);

        // 管理员始终拥有全部菜单（增量补齐新增菜单）
        syncAdminMenus(adminRole, menuRepository.findAll());

        // 普通用户首次初始化时绑定无需授权的基础页面（工作台、个人中心）
        if (roleMenuRepository.findByRoleId(userRole.getId()).isEmpty()) {
            roleMenuRepository.saveAll(Set.of(home, profile).stream()
                    .map(m -> new SysRoleMenu(userRole.getId(), m.getId()))
                    .toList());
        }

        SysUser admin = userRepository.findByUsername(initUsername).orElse(null);
        if (admin == null) {
            admin = new SysUser();
            admin.setUsername(initUsername);
            admin.setPassword(passwordEncoder.encode(initPassword));
            admin.setNickname(initNickname);
            admin.setStatus(1);
            admin.setRoleId(adminRole.getId());
            userRepository.save(admin);
            log.warn("已初始化默认管理员账号: {}，默认密码: {}，请登录后尽快修改密码", initUsername, initPassword);
        } else if (admin.getRoleId() == null) {
            // 兼容旧数据：早期创建的账号没有角色，统一补为普通用户，默认管理员补为 admin
            admin.setRoleId(initUsername.equals(admin.getUsername()) ? adminRole.getId() : userRole.getId());
            userRepository.save(admin);
        } else if (initUsername.equals(admin.getUsername()) && !adminRole.getId().equals(admin.getRoleId())) {
            admin.setRoleId(adminRole.getId());
            userRepository.save(admin);
        }
    }

    /** 兼容旧数据：老版本菜单没有 menuType，有子菜单的视为目录，其余视为页面 */
    private void normalizeMenuTypes() {
        for (SysMenu menu : menuRepository.findAll()) {
            if (menu.getMenuType() == null || menu.getMenuType().isBlank()) {
                boolean hasChildren = menuRepository.existsByParentId(menu.getId());
                menu.setMenuType(hasChildren ? SysMenu.TYPE_DIR : SysMenu.TYPE_PAGE);
                menuRepository.save(menu);
            }
        }
    }

    private SysRole ensureRole(String code, String name, String description) {
        return roleRepository.findByCode(code).orElseGet(() -> {
            SysRole role = new SysRole();
            role.setCode(code);
            role.setName(name);
            role.setDescription(description);
            role.setStatus(1);
            return roleRepository.save(role);
        });
    }

    private SysMenu ensureMenu(String parentId, String title, String name, String path,
                               String icon, String permission, List<String> actions, int sort, String menuType) {
        return menuRepository.findByName(name).orElseGet(() -> {
            SysMenu menu = new SysMenu();
            menu.setParentId(parentId);
            menu.setTitle(title);
            menu.setName(name);
            menu.setPath(path);
            menu.setIcon(icon);
            menu.setPermission(permission);
            if (SysMenu.TYPE_PAGE.equals(menuType) && permission != null && !permission.isBlank()) {
                menu.setPermissionCodes(SystemMenuService.buildPermissions(permission, actions));
            }
            menu.setSort(sort);
            menu.setStatus(1);
            menu.setMenuType(menuType);
            return menuRepository.save(menu);
        });
    }

    private void syncAdminMenus(SysRole adminRole, List<SysMenu> allMenus) {
        Set<String> existing = new HashSet<>(roleMenuRepository.findByRoleId(adminRole.getId()).stream()
                .map(SysRoleMenu::getMenuId)
                .toList());
        List<SysRoleMenu> missing = allMenus.stream()
                .filter(menu -> !SysMenu.TYPE_BUTTON.equals(menu.getMenuType()))
                .filter(menu -> !existing.contains(menu.getId()))
                .map(menu -> {
                    List<String> actions = SystemMenuService.actionsOf(menu);
                    return new SysRoleMenu(adminRole.getId(), menu.getId(),
                            actions.isEmpty() ? null : String.join(",", actions));
                })
                .toList();
        if (!missing.isEmpty()) {
            roleMenuRepository.saveAll(missing);
            roleMenuRepository.flush();
        }
    }
}
