package com.practice.springbootserver.service;

import cn.dev33.satoken.stp.StpUtil;
import com.practice.springbootserver.common.BusinessException;
import com.practice.springbootserver.dto.PageVO;
import com.practice.springbootserver.dto.PasswordResetRequest;
import com.practice.springbootserver.dto.UserRowVO;
import com.practice.springbootserver.dto.UserSaveRequest;
import com.practice.springbootserver.entity.SysRole;
import com.practice.springbootserver.entity.SysUser;
import com.practice.springbootserver.repository.SysRoleRepository;
import com.practice.springbootserver.repository.SysUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 用户管理（需 system:user 权限）
 */
@Service
@RequiredArgsConstructor
public class SystemUserService {

    private final SysUserRepository userRepository;
    private final SysRoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final RbacService rbacService;
    private final RefreshTokenService refreshTokenService;
    private final WsSessionRegistry wsSessionRegistry;

    @Value("${app.init.username:admin}")
    private String adminUsername;

    @Transactional(readOnly = true)
    public PageVO<UserRowVO> list(String keyword, int page, int size, boolean paged) {
        StpUtil.checkPermission("system:user");
        String kw = keyword == null ? "" : keyword.trim();
        Map<String, SysRole> roleMap = roleRepository.findAll().stream()
                .collect(Collectors.toMap(SysRole::getId, Function.identity()));
        if (!paged) {
            List<SysUser> rows = kw.isEmpty()
                    ? userRepository.findAll(Sort.by(Sort.Direction.ASC, "createdAt"))
                    : userRepository.findByUsernameContainingIgnoreCaseOrNicknameContainingIgnoreCaseOrderByCreatedAtAsc(kw, kw);
            List<UserRowVO> list = rows.stream()
                    .map(user -> UserRowVO.from(user, user.getRoleId() == null ? null : roleMap.get(user.getRoleId())))
                    .toList();
            return new PageVO<>(list.size(), list);
        }
        int pageIndex = Math.max(page, 1) - 1;
        int pageSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(pageIndex, pageSize, Sort.by(Sort.Direction.ASC, "createdAt"));
        Page<SysUser> result = kw.isEmpty()
                ? userRepository.findAll(pageable)
                : userRepository.findByUsernameContainingIgnoreCaseOrNicknameContainingIgnoreCase(kw, kw, pageable);
        List<UserRowVO> list = result.getContent().stream()
                .map(user -> UserRowVO.from(user, user.getRoleId() == null ? null : roleMap.get(user.getRoleId())))
                .toList();
        return new PageVO<>(result.getTotalElements(), list);
    }

    @Transactional
    public UserRowVO create(UserSaveRequest request) {
        StpUtil.checkPermission("system:user:add");
        String username = request == null || request.username() == null ? "" : request.username().trim();
        String password = request == null || request.password() == null ? "" : request.password();
        if (!username.matches("^[a-zA-Z0-9_]{3,32}$")) {
            throw new BusinessException("账号需为 3-32 位字母、数字或下划线");
        }
        if (password.length() < 6 || password.length() > 32) {
            throw new BusinessException("密码长度需为 6-32 位");
        }
        if (userRepository.existsByUsername(username)) {
            throw new BusinessException("账号已存在");
        }
        SysRole role = resolveRoleOrDefault(request == null ? null : request.roleId());
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(password));
        user.setNickname(trimToNull(request == null ? null : request.nickname()));
        user.setEmail(trimToNull(request == null ? null : request.email()));
        user.setStatus(request != null && Integer.valueOf(0).equals(request.status()) ? 0 : 1);
        user.setRoleId(role == null ? null : role.getId());
        userRepository.save(user);
        return UserRowVO.from(user, role);
    }

    @Transactional
    public UserRowVO update(String id, UserSaveRequest request) {
        StpUtil.checkPermission("system:user:edit");
        SysUser user = userRepository.findById(id).orElseThrow(() -> new BusinessException("用户不存在"));
        int nextStatus = request != null && Integer.valueOf(0).equals(request.status()) ? 0 : 1;
        String nextRoleId = request == null || request.roleId() == null ? user.getRoleId() : request.roleId();
        boolean roleOrStatusChanged = nextStatus != user.getStatus().intValue()
                || !Objects.equals(nextRoleId, user.getRoleId());
        if (roleOrStatusChanged) {
            if (id.equals(String.valueOf(StpUtil.getLoginId()))) {
                throw new BusinessException("不能修改当前登录账号的角色或状态");
            }
            if (adminUsername.equals(user.getUsername())) {
                throw new BusinessException("不能修改内置管理员账号的角色或状态");
            }
        }
        SysRole role = resolveRole(nextRoleId);
        if (request != null) {
            if (request.nickname() != null) {
                user.setNickname(trimToNull(request.nickname()));
            }
            if (request.email() != null) {
                user.setEmail(trimToNull(request.email()));
            }
        }
        user.setStatus(nextStatus);
        user.setRoleId(role == null ? null : role.getId());
        userRepository.save(user);
        if (nextStatus == 0) {
            // 禁用后立即踢下线并吊销刷新凭证，使其无法继续访问或静默恢复
            StpUtil.kickout(user.getId());
            wsSessionRegistry.pushKickOutByLoginId(user.getId(), "账号已被禁用，请重新登录");
            refreshTokenService.revoke(user.getId());
        }
        return UserRowVO.from(user, role);
    }

    @Transactional
    public void resetPassword(String id, PasswordResetRequest request) {
        StpUtil.checkPermission("system:user:edit");
        String password = request == null || request.password() == null ? "" : request.password();
        if (password.length() < 6 || password.length() > 32) {
            throw new BusinessException("密码长度需为 6-32 位");
        }
        SysUser user = userRepository.findById(id).orElseThrow(() -> new BusinessException("用户不存在"));
        user.setPassword(passwordEncoder.encode(password));
        userRepository.save(user);
        if (!id.equals(String.valueOf(StpUtil.getLoginId()))) {
            StpUtil.kickout(user.getId());
            wsSessionRegistry.pushKickOutByLoginId(user.getId(), "密码已被重置，请重新登录");
            refreshTokenService.revoke(user.getId());
        }
    }

    @Transactional
    public void delete(String id) {
        StpUtil.checkPermission("system:user:delete");
        SysUser user = userRepository.findById(id).orElseThrow(() -> new BusinessException("用户不存在"));
        if (id.equals(String.valueOf(StpUtil.getLoginId()))) {
            throw new BusinessException("不能删除当前登录账号");
        }
        if (adminUsername.equals(user.getUsername())) {
            throw new BusinessException("不能删除内置管理员账号");
        }
        StpUtil.kickout(user.getId());
        wsSessionRegistry.pushKickOutByLoginId(user.getId(), "账号已被删除，请重新登录");
        refreshTokenService.revoke(user.getId());
        userRepository.delete(user);
    }

    /** roleId 为空时默认使用普通用户角色 */
    private SysRole resolveRoleOrDefault(String roleId) {
        if (roleId != null) {
            return resolveRole(roleId);
        }
        return roleRepository.findByCode(RbacService.ROLE_USER).orElse(null);
    }

    private SysRole resolveRole(String roleId) {
        if (roleId == null) {
            return null;
        }
        return roleRepository.findById(roleId)
                .orElseThrow(() -> new BusinessException("角色不存在"));
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
