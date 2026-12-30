package com.practice.springbootserver.service;

import cn.dev33.satoken.stp.StpUtil;
import com.practice.springbootserver.common.BusinessException;
import com.practice.springbootserver.dto.PageVO;
import com.practice.springbootserver.dto.RoleMenuGrantVO;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 角色管理（需 system:role 权限），负责角色与页面权限（查看/增/改/删）的分配
 */
@Service
@RequiredArgsConstructor
public class SystemRoleService {

    private final SysRoleRepository roleRepository;
    private final SysMenuRepository menuRepository;
    private final SysRoleMenuRepository roleMenuRepository;
    private final SysUserRepository userRepository;

    @Transactional(readOnly = true)
    public PageVO<RoleVO> list(String keyword, int page, int size, boolean paged) {
        StpUtil.checkPermission("system:role");
        String kw = keyword == null ? "" : keyword.trim();
        if (!paged) {
            List<SysRole> rows = roleRepository.findAll(Sort.by(Sort.Direction.ASC, "createdAt"));
            if (!kw.isEmpty()) {
                rows = rows.stream().filter(role -> matchesKeyword(role, kw)).toList();
            }
            List<RoleVO> list = rows.stream()
                    .map(role -> RoleVO.from(role, grantsOf(role.getId())))
                    .toList();
            return new PageVO<>(list.size(), list);
        }
        int pageIndex = Math.max(page, 1) - 1;
        int pageSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(pageIndex, pageSize, Sort.by(Sort.Direction.ASC, "createdAt"));
        Page<SysRole> result = kw.isEmpty()
                ? roleRepository.findAll(pageable)
                : roleRepository.findByCodeContainingIgnoreCaseOrNameContainingIgnoreCaseOrDescriptionContainingIgnoreCase(
                        kw, kw, kw, pageable);
        List<RoleVO> list = result.getContent().stream()
                .map(role -> RoleVO.from(role, grantsOf(role.getId())))
                .toList();
        return new PageVO<>(result.getTotalElements(), list);
    }

    private static boolean matchesKeyword(SysRole role, String kw) {
        String lower = kw.toLowerCase();
        return containsIgnoreCase(role.getCode(), lower)
                || containsIgnoreCase(role.getName(), lower)
                || containsIgnoreCase(role.getDescription(), lower);
    }

    private static boolean containsIgnoreCase(String value, String lowerKeyword) {
        return value != null && value.toLowerCase().contains(lowerKeyword);
    }

    /** 用户管理页面分配角色用的下拉选项 */
    @Transactional(readOnly = true)
    public List<RoleOptionVO> options() {
        StpUtil.checkPermissionOr("system:user", "system:role");
        return roleRepository.findAll(Sort.by(Sort.Direction.ASC, "createdAt")).stream()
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
        saveGrants(role.getId(), request.menus());
        return RoleVO.from(role, grantsOf(role.getId()));
    }

    @Transactional
    public RoleVO update(String id, RoleSaveRequest request) {
        StpUtil.checkPermission("system:role:edit");
        SysRole role = roleRepository.findById(id).orElseThrow(() -> new BusinessException("角色不存在"));
        boolean builtin = isBuiltin(role.getCode());
        role.setName(requireName(request == null ? null : request.name()));
        role.setDescription(trimToNull(request == null ? null : request.description()));
        if (!builtin) {
            role.setStatus(request != null && Integer.valueOf(0).equals(request.status()) ? 0 : 1);
        }
        roleRepository.save(role);
        if (request != null && request.menus() != null) {
            saveGrants(role.getId(), request.menus());
        }
        return RoleVO.from(role, grantsOf(role.getId()));
    }

    @Transactional
    public void delete(String id) {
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

    /** 保存角色页面权限：每条记录代表可查看该页面，actions 为该页面授予的增/改/删操作权限 */
    private void saveGrants(String roleId, List<RoleMenuGrantVO> grants) {
        roleMenuRepository.deleteByRoleId(roleId);
        // 先 flush 删除，避免与随后插入的新关联触发 (role_id, menu_id) 唯一约束冲突
        roleMenuRepository.flush();
        if (grants == null || grants.isEmpty()) {
            return;
        }
        List<String> menuIds = grants.stream()
                .filter(Objects::nonNull)
                .map(RoleMenuGrantVO::menuId)
                .filter(menuId -> menuId != null && !menuId.isBlank())
                .distinct()
                .toList();
        Map<String, SysMenu> menuMap = menuRepository.findAllById(menuIds).stream()
                .collect(Collectors.toMap(SysMenu::getId, Function.identity()));
        Map<String, List<String>> merged = new LinkedHashMap<>();
        for (RoleMenuGrantVO grant : grants) {
            if (grant == null || grant.menuId() == null || grant.menuId().isBlank()) {
                continue;
            }
            SysMenu menu = menuMap.get(grant.menuId());
            if (menu == null || SysMenu.TYPE_BUTTON.equals(menu.getMenuType())) {
                continue;
            }
            List<String> actions = merged.computeIfAbsent(menu.getId(), key -> new ArrayList<>());
            List<String> allowed = SystemMenuService.actionsOf(menu);
            if (grant.actions() != null) {
                for (String raw : grant.actions()) {
                    String action = raw == null ? "" : raw.trim();
                    if (allowed.contains(action) && !actions.contains(action)) {
                        actions.add(action);
                    }
                }
            }
        }
        List<SysRoleMenu> rows = new ArrayList<>();
        merged.forEach((menuId, actions) -> {
            List<String> ordered = SystemMenuService.ACTION_ORDER.stream()
                    .filter(actions::contains)
                    .toList();
            rows.add(new SysRoleMenu(roleId, menuId, ordered.isEmpty() ? null : String.join(",", ordered)));
        });
        roleMenuRepository.saveAll(rows);
    }

    private List<RoleMenuGrantVO> grantsOf(String roleId) {
        return roleMenuRepository.findByRoleId(roleId).stream()
                .map(row -> new RoleMenuGrantVO(row.getMenuId(), row.actionList()))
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
