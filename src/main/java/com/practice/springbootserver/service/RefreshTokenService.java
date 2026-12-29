package com.practice.springbootserver.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 刷新凭证（refreshToken）管理：
 * 登录成功后签发，有效期 30 天；App 发现登录 token 过期时用它静默换新 token（无感刷新）。
 * 存储结构：
 * - practice:refresh:token:&lt;refreshToken&gt; = "userId|deviceType"（一次性使用，消费即删除）
 * - practice:refresh:user:&lt;userId&gt;:&lt;deviceType&gt; = Set&lt;refreshToken&gt;（用于退出 / 踢人 / 禁用 / 改密时整体吊销）
 * 同一设备类型重新登录会作废旧凭证，避免旧凭证把新会话顶下线
 */
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final String TOKEN_KEY_PREFIX = "practice:refresh:token:";
    private static final String USER_KEY_PREFIX = "practice:refresh:user:";
    /** 刷新凭证有效期：30 天 */
    private static final long EXPIRE_SECONDS = 30L * 24 * 60 * 60;
    private static final String DEVICE_PC = "PC";
    private static final String DEVICE_H5 = "H5";

    private final StringRedisTemplate redisTemplate;

    /** 为指定用户 + 设备类型签发新的刷新凭证（同设备类型旧凭证立即失效） */
    public String issue(Long userId, String deviceType) {
        String type = normalizeType(deviceType);
        revokeByDevice(userId, type);

        String refreshToken = (UUID.randomUUID().toString() + UUID.randomUUID().toString()).replace("-", "");
        redisTemplate.opsForValue().set(
                TOKEN_KEY_PREFIX + refreshToken,
                userId + "|" + type,
                EXPIRE_SECONDS,
                TimeUnit.SECONDS
        );
        String setKey = userSetKey(userId, type);
        redisTemplate.opsForSet().add(setKey, refreshToken);
        redisTemplate.expire(setKey, EXPIRE_SECONDS, TimeUnit.SECONDS);
        return refreshToken;
    }

    /** 消费刷新凭证（一次性）：有效时返回对应用户与设备类型，同时删除该凭证 */
    public RefreshInfo consume(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return null;
        }
        String token = refreshToken.trim();
        String tokenKey = TOKEN_KEY_PREFIX + token;
        String value = redisTemplate.opsForValue().get(tokenKey);
        if (value == null || value.isBlank()) {
            return null;
        }
        redisTemplate.delete(tokenKey);

        int sep = value.indexOf('|');
        Long userId;
        String deviceType;
        try {
            if (sep <= 0) {
                userId = Long.parseLong(value);
                deviceType = DEVICE_PC;
            } else {
                userId = Long.parseLong(value.substring(0, sep));
                deviceType = normalizeType(value.substring(sep + 1));
            }
        } catch (NumberFormatException e) {
            return null;
        }
        redisTemplate.opsForSet().remove(userSetKey(userId, deviceType), token);
        return new RefreshInfo(userId, deviceType);
    }

    /** 吊销该用户全部刷新凭证（踢下线 / 禁用 / 重置密码 / 删除用户时调用） */
    public void revoke(Long userId) {
        revokeByDevice(userId, DEVICE_PC);
        revokeByDevice(userId, DEVICE_H5);
    }

    /** 吊销该用户指定设备类型的刷新凭证（退出登录时调用，不影响其他端） */
    public void revokeByDevice(Long userId, String deviceType) {
        if (userId == null) {
            return;
        }
        String type = normalizeType(deviceType);
        String setKey = userSetKey(userId, type);
        Set<String> tokens = redisTemplate.opsForSet().members(setKey);
        if (tokens != null) {
            for (String token : tokens) {
                if (token != null && !token.isBlank()) {
                    redisTemplate.delete(TOKEN_KEY_PREFIX + token);
                }
            }
        }
        redisTemplate.delete(setKey);
    }

    private static String userSetKey(Long userId, String type) {
        return USER_KEY_PREFIX + userId + ":" + type;
    }

    private static String normalizeType(String deviceType) {
        return DEVICE_H5.equalsIgnoreCase(deviceType) ? DEVICE_H5 : DEVICE_PC;
    }

    public record RefreshInfo(Long userId, String deviceType) {
    }
}
