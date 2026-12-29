package com.practice.springbootserver.service;

import cn.dev33.satoken.stp.SaTokenInfo;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import com.practice.springbootserver.common.BusinessException;
import com.practice.springbootserver.dto.LoginRequest;
import com.practice.springbootserver.dto.LoginResponse;
import com.practice.springbootserver.dto.UserInfoVO;
import com.practice.springbootserver.entity.SysUser;
import com.practice.springbootserver.repository.SysUserRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final SysUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final OnlineSessionService onlineSessionService;

    /**
     * 账号密码登录：校验通过后由 Sa-Token 签发 token（存入 Redis，支持多端在线与踢人下线）
     */
    public LoginResponse login(LoginRequest request, HttpServletRequest httpRequest) {
        String username = request == null || request.username() == null ? "" : request.username().trim();
        String password = request == null || request.password() == null ? "" : request.password();
        if (username.isEmpty() || password.isEmpty()) {
            throw new BusinessException("请输入账号和密码");
        }

        SysUser user = userRepository.findByUsername(username)
                .orElseThrow(() -> new BusinessException("账号或密码错误"));
        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new BusinessException("账号或密码错误");
        }
        if (!Integer.valueOf(1).equals(user.getStatus())) {
            throw new BusinessException(HttpStatus.FORBIDDEN.value(), "账号已被禁用，请联系管理员");
        }

        String userAgent = httpRequest.getHeader("User-Agent");
        SaLoginParameter loginParameter = SaLoginParameter.create()
                .setDeviceType(OnlineSessionService.resolveDeviceType(userAgent))
                .setDeviceId(UUID.randomUUID().toString());

        StpUtil.login(user.getId(), loginParameter);
        SaTokenInfo tokenInfo = StpUtil.getTokenInfo();
        onlineSessionService.recordLogin(httpRequest);

        return new LoginResponse(
                tokenInfo.getTokenName(),
                tokenInfo.getTokenValue(),
                tokenInfo.getTokenTimeout(),
                UserInfoVO.from(user)
        );
    }

    public UserInfoVO profile() {
        long userId = StpUtil.getLoginIdAsLong();
        SysUser user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED.value(), "登录用户不存在，请重新登录"));
        if (!Integer.valueOf(1).equals(user.getStatus())) {
            StpUtil.logout();
            throw new BusinessException(HttpStatus.FORBIDDEN.value(), "账号已被禁用，请联系管理员");
        }
        return UserInfoVO.from(user);
    }

    public void logout() {
        if (StpUtil.isLogin()) {
            StpUtil.logout();
        }
    }
}
