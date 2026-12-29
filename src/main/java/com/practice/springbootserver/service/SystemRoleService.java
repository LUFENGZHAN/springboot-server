package com.practice.springbootserver.service;

import cn.dev33.satoken.stp.StpUtil;
import com.practice.springbootserver.common.BusinessException;
import com.practice.springbootserver.dto.RoleOptionVO;
import com.practice.springbootserver.dto.RoleSaveRequest;
import com.practice.springbootserver.dto.RoleVO;
import com.practice.springbootserver.entity.SysMenu;
import com.practice.springbootserver.entity.SysRole;
import com.practice.springbootserver.entity.SysRoleMenu;
import com.practice.springbootserver.repository.SysMenuRepository;
import com.practice.springbootserver.repository.SysRoleMenuRepository;
import com.practice.springbootserver.repository.SysRoleRepository;
import com.practice.springbootserver.repository.SysUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 角色管理（需 system:role 权限），负责角色与菜单权限的分配
 */
@Service
@RequiredArgsConstructor
public class SystemRoleService {

    private final SysRoleRepository roleRepository;
    private final SysMenuRepository menuRepository;
    private final SysRoleMenuRepository roleMenuRepository;
    private final SysUserRepository userRepository;

    @Transactional(readOnly = true)
    public List<RoleVO> list() {
        StpUtil.checkPermission("system:role");
        return roleRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(role -> RoleVO.from(role, menuIdsOf(role.getId())))
                .toList();
    }

    /** 用户管理页面分配角色用的下拉选项 */
    @Transactional(readOnly = true)
    public List<RoleOptionVO> options() {
        StpUtil.checkPermissionOr("system:user", "system:role");
        return roleRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .filter(role -> Integer.valueOf(1).equals(role.getStatus()))
                .map(role -> new RoleOptionVO(role.getId(), role.getCode(), role.getName()))
                .toList();
    }

    @Transactional
    public RoleVO create(RoleSaveRequest request) {
        StpUtil.checkPermission("system:role:add");
        String code = request == null || request.code() == null ? "" : request.code().trim();
        if (!code.matches("^[a-zA-Z][a-zA-Z0-9_:\\-]{1,31}$")) {
            throw new BusinessException("角色编码需为 2-32 位字母开头，可包含字母、数字、下划线、冒号、横线");
        }
        String name = requireName(request == null ? null : request.name());
        if (roleRepository.existsByCode(code)) {
            throw new BusinessException("角色编码已存在");
        }
        SysRole role = new SysRole();
        role.setCode(code);
        role.setName(name);
        role.setDescription(trimToNull(request.description()));
        role.setStatus(request.status() != null && Integer.valueOf(0).equals(request.status()) ? 0 : 1);
        roleRepository.save(role);
        saveMenus(role.getId(), request.menuIds());
        return RoleVO.from(role, menuIdsOf(role.getId()));
    }

    @Transactional
    public RoleVO update(Long id, RoleSaveRequest request) {
        StpUtil.checkPermission("system:role:edit");
        SysRole role = roleRepository.findById(id).orElseThrow(() -> new BusinessException("角色不存在"));
        boolean builtin = isBuiltin(role.getCode());
        role.setName(requireName(request == null ? null : request.name()));
        role.setDescription(trimToNull(request == null ? null : request.description()));
        if (!builtin) {
            role.setStatus(request != null && Integer.valueOf(0).equals(request.status()) ? 0 : 1);
        }
        roleRepository.save(role);
        if (request != null && request.menuIds() != null) {
            saveMenus(role.getId(), request.menuIds());
        }
        return RoleVO.from(role, menuIdsOf(role.getId()));
    }

    @Transactional
    public void delete(Long id) {
        StpUtil.checkPermission("system:role:delete");
        SysRole role = roleRepository.findById(id).orElseThrow(() -> new BusinessException("角色不存在"));
        if (isBuiltin(role.getCode())) {
            throw new BusinessException("内置角色不能删除");
        }
        if (userRepository.existsByRoleId(id)) {
            throw new BusinessException("该角色下还有用户，请先调整这些用户的角色");
        }
        roleMenuRepository.deleteByRoleId(id);
        roleMenuRepository.flush();
        roleRepository.delete(role);
    }

    private void saveMenus(Long roleId, List<Long> menuIds) {
        roleMenuRepository.deleteByRoleId(roleId);
        // 先 flush 删除，避免与随后插入的新关联触发 (role_id, menu_id) 唯一约束冲突
        roleMenuRepository.flush();
        if (menuIds == null || menuIds.isEmpty()) {
            return;
        }
        List<Long> validMenuIds = menuRepository.findAllById(menuIds.stream().distinct().toList()).stream()
                .map(SysMenu::getId)
                .toList();
        if (validMenuIds.isEmpty()) {
            return;
        }
        roleMenuRepository.saveAll(validMenuIds.stream()
                .map(menuId -> new SysRoleMenu(roleId, menuId))
                .toList());
    }

    private List<Long> menuIdsOf(Long roleId) {
        return roleMenuRepository.findByRoleId(roleId).stream()
                .map(SysRoleMenu::getMenuId)
                .toList();
    }

    private static boolean isBuiltin(String code) {
        return RbacService.ROLE_ADMIN.equals(code) || RbacService.ROLE_USER.equals(code);
    }

    private static String requireName(String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            throw new BusinessException("角色名称不能为空");
        }
        if (trimmed.length() > 64) {
            throw new BusinessException("角色名称不能超过 64 个字符");
        }
        return trimmed;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
