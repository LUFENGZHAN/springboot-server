package com.practice.springbootserver.service;

import com.practice.springbootserver.dto.UserInfoVO;
import com.practice.springbootserver.entity.SysMenu;
import com.practice.springbootserver.entity.SysRole;
import com.practice.springbootserver.entity.SysRoleMenu;
import com.practice.springbootserver.entity.SysUser;
import com.practice.springbootserver.repository.SysMenuRepository;
import com.practice.springbootserver.repository.SysRoleMenuRepository;
import com.practice.springbootserver.repository.SysRoleRepository;
import com.practice.springbootserver.repository.SysUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * RBAC 查询：用户 -> 角色 -> 菜单权限标识
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RbacService {

    public static final String ROLE_ADMIN = "admin";
    public static final String ROLE_USER = "user";
    /** 管理员通配权限，Sa-Token 中 * 可匹配任意权限标识 */
    public static final String ALL_PERMISSION = "*";

    private final SysUserRepository userRepository;
    private final SysRoleRepository roleRepository;
    private final SysMenuRepository menuRepository;
    private final SysRoleMenuRepository roleMenuRepository;
    private final FileStorageService fileStorageService;

    public SysRole findRole(Long roleId) {
        if (roleId == null) {
            return null;
        }
        return roleRepository.findById(roleId).orElse(null);
    }

    public SysRole findUserRole(Long userId) {
        if (userId == null) {
            return null;
        }
        return userRepository.findById(userId)
                .map(SysUser::getRoleId)
                .map(this::findRole)
                .orElse(null);
    }

    /** 角色编码列表（供 Sa-Token getRoleList 使用） */
    public List<String> getRoleCodes(Long userId) {
        SysRole role = findUserRole(userId);
        if (role == null || !Integer.valueOf(1).equals(role.getStatus())) {
            return List.of();
        }
        return List.of(role.getCode());
    }

    /** 权限标识列表（供 Sa-Token getPermissionList 与前端菜单过滤使用） */
    public List<String> getPermissionCodes(Long userId) {
        SysRole role = findUserRole(userId);
        if (role == null || !Integer.valueOf(1).equals(role.getStatus())) {
            return List.of();
        }
        if (ROLE_ADMIN.equals(role.getCode())) {
            return List.of(ALL_PERMISSION);
        }
        List<Long> menuIds = roleMenuRepository.findByRoleId(role.getId()).stream()
                .map(SysRoleMenu::getMenuId)
                .toList();
        if (menuIds.isEmpty()) {
            return List.of();
        }
        return menuRepository.findAllById(menuIds).stream()
                .filter(menu -> Integer.valueOf(1).equals(menu.getStatus()))
                .map(SysMenu::getPermission)
                .filter(permission -> permission != null && !permission.isBlank())
                .distinct()
                .toList();
    }

    /** 组装返回给前端的用户信息（含角色与权限标识；头像地址按当前请求补全为完整 URL） */
    public UserInfoVO buildUserInfo(SysUser user) {
        SysRole role = findRole(user.getRoleId());
        List<String> permissions = role != null && Integer.valueOf(1).equals(role.getStatus())
                ? getPermissionCodes(user.getId())
                : List.of();
        return UserInfoVO.from(user, role, permissions, fileStorageService.toFullUrl(user.getAvatar()));
    }
}
