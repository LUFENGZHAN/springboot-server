package com.practice.springbootserver.config;

import cn.dev33.satoken.stp.StpInterface;
import com.practice.springbootserver.service.RbacService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Sa-Token 权限数据源：权限与角色均从用户 -> 角色 -> 菜单 实时查询数据库，
 * 因此角色授权变更后无需让用户重新登录即可生效
 */
@Component
@RequiredArgsConstructor
public class StpInterfaceImpl implements StpInterface {

    private final RbacService rbacService;

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        Long userId = toUserId(loginId);
        return userId == null ? List.of() : rbacService.getPermissionCodes(userId);
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        Long userId = toUserId(loginId);
        return userId == null ? List.of() : rbacService.getRoleCodes(userId);
    }

    private Long toUserId(Object loginId) {
        try {
            return Long.valueOf(String.valueOf(loginId));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
