package com.practice.springbootserver.service;

import cn.dev33.satoken.stp.SaTokenInfo;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import com.practice.springbootserver.common.BusinessException;
import com.practice.springbootserver.dto.QrCreateVO;
import com.practice.springbootserver.dto.QrStatusVO;
import com.practice.springbootserver.dto.UserInfoVO;
import com.practice.springbootserver.entity.SysUser;
import com.practice.springbootserver.repository.SysUserRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 扫码登录：Web 端生成二维码（ticket 存 Redis，120 秒有效），App 扫码后携带自身登录态调用 confirm 确认，
 * Web 端轮询 status 拿到 CONFIRMED 时由服务端签发登录 token
 */
@Service
@RequiredArgsConstructor
public class QrLoginService {

    public static final String STATUS_WAITING = "WAITING";
    public static final String STATUS_CONFIRMED = "CONFIRMED";
    public static final String STATUS_EXPIRED = "EXPIRED";

    private static final String KEY_PREFIX = "practice:qr:login:";
    private static final String FIELD_STATUS = "status";
    private static final String FIELD_USER_ID = "userId";
    private static final long EXPIRE_SECONDS = 120;

    private final StringRedisTemplate redisTemplate;
    private final SysUserRepository userRepository;
    private final OnlineSessionService onlineSessionService;
    private final RbacService rbacService;

    /** 生成登录二维码 ticket */
    public QrCreateVO create() {
        String ticket = UUID.randomUUID().toString().replace("-", "");
        String key = KEY_PREFIX + ticket;
        HashOperations<String, String, String> hash = redisTemplate.opsForHash();
        hash.put(key, FIELD_STATUS, STATUS_WAITING);
        redisTemplate.expire(key, EXPIRE_SECONDS, TimeUnit.SECONDS);
        // 二维码内容：App 扫码后从链接中取出 ticket，再调用 /auth/qr/confirm
        return new QrCreateVO(ticket, "practice://qr-login?ticket=" + ticket, EXPIRE_SECONDS);
    }

    /** 轮询扫码状态；已确认时签发 token 并一次性作废二维码 */
    public QrStatusVO status(String ticket, HttpServletRequest request) {
        if (ticket == null || ticket.isBlank()) {
            return QrStatusVO.of(STATUS_EXPIRED);
        }
        String key = KEY_PREFIX + ticket.trim();
        HashOperations<String, String, String> hash = redisTemplate.opsForHash();
        String status = hash.get(key, FIELD_STATUS);
        if (status == null) {
            return QrStatusVO.of(STATUS_EXPIRED);
        }
        if (!STATUS_CONFIRMED.equals(status)) {
            return QrStatusVO.of(status);
        }
        String userIdText = hash.get(key, FIELD_USER_ID);
        redisTemplate.delete(key);
        if (userIdText == null) {
            return QrStatusVO.of(STATUS_EXPIRED);
        }
        SysUser user;
        try {
            user = userRepository.findById(Long.parseLong(userIdText))
                    .orElseThrow(() -> new BusinessException("扫码确认的账号不存在"));
        } catch (NumberFormatException e) {
            throw new BusinessException("扫码确认的账号不存在");
        }
        if (!Integer.valueOf(1).equals(user.getStatus())) {
            throw new BusinessException(403, "账号已被禁用，请联系管理员");
        }

        SaLoginParameter loginParameter = SaLoginParameter.create()
                .setDeviceType(OnlineSessionService.resolveDeviceType(request.getHeader("User-Agent")))
                .setDeviceId(UUID.randomUUID().toString());
        StpUtil.login(user.getId(), loginParameter);
        SaTokenInfo tokenInfo = StpUtil.getTokenInfo();
        onlineSessionService.recordLogin(request);

        UserInfoVO userInfo = rbacService.buildUserInfo(user);
        return QrStatusVO.confirmed(
                tokenInfo.getTokenName(),
                tokenInfo.getTokenValue(),
                tokenInfo.getTokenTimeout(),
                userInfo
        );
    }

    /** App 端确认登录：调用方必须已登录，userId 为 App 当前登录账号 */
    public void confirm(String ticket, Long userId) {
        if (ticket == null || ticket.isBlank()) {
            throw new BusinessException("缺少二维码标识");
        }
        String key = KEY_PREFIX + ticket.trim();
        HashOperations<String, String, String> hash = redisTemplate.opsForHash();
        String status = hash.get(key, FIELD_STATUS);
        if (status == null) {
            throw new BusinessException("二维码已过期，请刷新后重试");
        }
        if (STATUS_CONFIRMED.equals(status)) {
            throw new BusinessException("该二维码已确认，无需重复操作");
        }
        hash.put(key, FIELD_STATUS, STATUS_CONFIRMED);
        hash.put(key, FIELD_USER_ID, String.valueOf(userId));
    }
}
