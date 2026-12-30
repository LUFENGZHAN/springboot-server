package com.practice.springbootserver.service;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.stp.SaTokenInfo;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import com.practice.springbootserver.common.BusinessException;
import com.practice.springbootserver.dto.FileVO;
import com.practice.springbootserver.dto.LoginRequest;
import com.practice.springbootserver.dto.LoginResponse;
import com.practice.springbootserver.dto.RegisterRequest;
import com.practice.springbootserver.dto.UserInfoVO;
import com.practice.springbootserver.entity.SysRole;
import com.practice.springbootserver.entity.SysUser;
import com.practice.springbootserver.repository.SysRoleRepository;
import com.practice.springbootserver.repository.SysUserRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final SysUserRepository userRepository;
    private final SysRoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final OnlineSessionService onlineSessionService;
    private final RbacService rbacService;
    private final RefreshTokenService refreshTokenService;
    private final FileStorageService fileStorageService;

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
        String deviceType = OnlineSessionService.resolveDeviceType(userAgent);
        SaLoginParameter loginParameter = SaLoginParameter.create()
                .setDeviceType(deviceType)
                .setDeviceId(UUID.randomUUID().toString());

        StpUtil.login(user.getId(), loginParameter);
        SaTokenInfo tokenInfo = StpUtil.getTokenInfo();
        onlineSessionService.recordLogin(httpRequest);
        String refreshToken = refreshTokenService.issue(user.getId(), deviceType);

        return new LoginResponse(
                tokenInfo.getTokenName(),
                tokenInfo.getTokenValue(),
                tokenInfo.getTokenTimeout(),
                refreshToken,
                rbacService.buildUserInfo(user)
        );
    }

    /**
     * 无感刷新登录态：用登录时下发的一次性 refreshToken 换取新的登录凭证。
     * App 在接口返回 401（登录过期 / 凭证无效）时静默调用，成功则自动重试原请求
     */
    public LoginResponse refresh(String refreshToken, HttpServletRequest httpRequest) {
        RefreshTokenService.RefreshInfo info = refreshTokenService.consume(refreshToken);
        if (info == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED.value(), "登录已过期，请重新登录");
        }
        SysUser user = userRepository.findById(info.userId())
                .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED.value(), "登录用户不存在，请重新登录"));
        if (!Integer.valueOf(1).equals(user.getStatus())) {
            throw new BusinessException(HttpStatus.FORBIDDEN.value(), "账号已被禁用，请联系管理员");
        }

        SaLoginParameter loginParameter = SaLoginParameter.create()
                .setDeviceType(info.deviceType())
                .setDeviceId(UUID.randomUUID().toString());
        StpUtil.login(user.getId(), loginParameter);
        SaTokenInfo tokenInfo = StpUtil.getTokenInfo();
        onlineSessionService.recordLogin(httpRequest);
        String nextRefreshToken = refreshTokenService.issue(user.getId(), info.deviceType());

        return new LoginResponse(
                tokenInfo.getTokenName(),
                tokenInfo.getTokenValue(),
                tokenInfo.getTokenTimeout(),
                nextRefreshToken,
                rbacService.buildUserInfo(user)
        );
    }

    /**
     * 自助注册：新账号默认分配普通用户角色（user），不自动登录，需返回登录页登录
     */
    @Transactional
    public UserInfoVO register(RegisterRequest request) {
        String username = request == null || request.username() == null ? "" : request.username().trim();
        String password = request == null || request.password() == null ? "" : request.password();
        String nickname = request == null || request.nickname() == null ? "" : request.nickname().trim();
        if (!username.matches("^[a-zA-Z0-9_]{3,32}$")) {
            throw new BusinessException("账号需为 3-32 位字母、数字或下划线");
        }
        if (password.length() < 6 || password.length() > 32) {
            throw new BusinessException("密码长度需为 6-32 位");
        }
        if (nickname.isEmpty()) {
            nickname = username;
        }
        if (nickname.length() > 64) {
            throw new BusinessException("昵称不能超过 64 个字符");
        }
        if (userRepository.existsByUsername(username)) {
            throw new BusinessException("账号已存在，请更换后重试");
        }
        SysRole defaultRole = roleRepository.findByCode(RbacService.ROLE_USER)
                .orElseThrow(() -> new BusinessException("系统默认角色未初始化，请联系管理员"));

        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(password));
        user.setNickname(nickname);
        user.setRoleId(defaultRole.getId());
        user.setStatus(1);
        userRepository.save(user);
        return rbacService.buildUserInfo(user);
    }

    public UserInfoVO profile() {
        String userId = String.valueOf(StpUtil.getLoginId());
        SysUser user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED.value(), "登录用户不存在，请重新登录"));
        if (!Integer.valueOf(1).equals(user.getStatus())) {
            StpUtil.logout();
            throw new BusinessException(HttpStatus.FORBIDDEN.value(), "账号已被禁用，请联系管理员");
        }
        return rbacService.buildUserInfo(user);
    }

    /**
     * 上传并更新当前登录用户头像（仅支持常见图片格式，不超过 5MB），旧的本地上传头像文件会被清理
     */
    @Transactional
    public UserInfoVO updateAvatar(MultipartFile file) {
        String userId = String.valueOf(StpUtil.getLoginId());
        SysUser user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED.value(), "登录用户不存在，请重新登录"));
        if (!Integer.valueOf(1).equals(user.getStatus())) {
            throw new BusinessException(HttpStatus.FORBIDDEN.value(), "账号已被禁用，请联系管理员");
        }
        FileVO stored = fileStorageService.storeImage(file);
        String oldAvatar = user.getAvatar();
        // 数据库保存相对路径 /uploads/...，接口返回时由 buildUserInfo 补全为完整 URL
        user.setAvatar(stored.url());
        userRepository.save(user);
        fileStorageService.deleteByUrl(oldAvatar);
        return rbacService.buildUserInfo(user);
    }

    public void logout() {
        if (StpUtil.isLogin()) {
            String userId = String.valueOf(StpUtil.getLoginId());
            // 仅吊销当前设备类型的刷新凭证，不影响其他端（如 App 退出不影响网页端）
            String userAgent = null;
            try {
                userAgent = SaHolder.getRequest().getHeader("User-Agent");
            } catch (Exception ignored) {
                // 非 Web 上下文时按 PC 处理
            }
            refreshTokenService.revokeByDevice(userId, OnlineSessionService.resolveDeviceType(userAgent));
            StpUtil.logout();
        }
    }
}
