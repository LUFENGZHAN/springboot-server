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
 * 扫码登录状态机（ticket 存 Redis Hash，有效期 120 秒）：
 * WAITING（待扫码）→ SCANNED（App 已扫描，待确认）→ CONFIRMED（App 确认，Web 轮询取 token）
 *                                  ↘ CANCELED（App 取消，本次登录作废）
 * 任意阶段超时未完成 → EXPIRED
 */
@Service
@RequiredArgsConstructor
public class QrLoginService {

    public static final String STATUS_WAITING = "WAITING";
    public static final String STATUS_SCANNED = "SCANNED";
    public static final String STATUS_CONFIRMED = "CONFIRMED";
    public static final String STATUS_CANCELED = "CANCELED";
    public static final String STATUS_EXPIRED = "EXPIRED";

    private static final String KEY_PREFIX = "practice:qr:login:";
    private static final String FIELD_STATUS = "status";
    private static final String FIELD_SCANNER_ID = "scannerId";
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
        // 二维码内容：App 扫码后从链接中取出 ticket，再调用 /api/app/auth/qr/scan、/api/app/auth/qr/confirm 或 /api/app/auth/qr/cancel
        return new QrCreateVO(ticket, "practice://qr-login?ticket=" + ticket, EXPIRE_SECONDS);
    }

    /** App 扫码上报：状态变为 SCANNED，Web 端可展示「已扫描，请在手机上确认」 */
    public void scan(String ticket, Long userId) {
        String key = requireKey(ticket);
        HashOperations<String, String, String> hash = redisTemplate.opsForHash();
        String status = hash.get(key, FIELD_STATUS);
        if (status == null) {
            throw new BusinessException("二维码已过期，请刷新后重试");
        }
        if (STATUS_CONFIRMED.equals(status)) {
            throw new BusinessException("该二维码已确认，无需重复扫描");
        }
        if (STATUS_CANCELED.equals(status)) {
            throw new BusinessException("该二维码已取消，请在网页端刷新后重试");
        }
        hash.put(key, FIELD_STATUS, STATUS_SCANNED);
        hash.put(key, FIELD_SCANNER_ID, String.valueOf(userId));
        // 重新扫码时续期，给用户留出确认时间
        redisTemplate.expire(key, EXPIRE_SECONDS, TimeUnit.SECONDS);
    }

    /** App 确认登录：仅已扫描且为本人扫描的二维码可确认 */
    public void confirm(String ticket, Long userId) {
        String key = requireKey(ticket);
        HashOperations<String, String, String> hash = redisTemplate.opsForHash();
        String status = hash.get(key, FIELD_STATUS);
        if (status == null) {
            throw new BusinessException("二维码已过期，请刷新后重试");
        }
        if (STATUS_CONFIRMED.equals(status)) {
            throw new BusinessException("该二维码已确认，无需重复操作");
        }
        if (STATUS_CANCELED.equals(status)) {
            throw new BusinessException("该二维码已取消，请在网页端刷新后重试");
        }
        if (!STATUS_SCANNED.equals(status)) {
            throw new BusinessException("请先扫描二维码后再确认登录");
        }
        String scannerId = hash.get(key, FIELD_SCANNER_ID);
        if (scannerId != null && !scannerId.equals(String.valueOf(userId))) {
            throw new BusinessException(403, "只能确认本人扫描的登录请求");
        }
        hash.put(key, FIELD_STATUS, STATUS_CONFIRMED);
        hash.put(key, FIELD_USER_ID, String.valueOf(userId));
    }

    /** App 取消登录：仅本人扫描且尚未确认的二维码可取消，取消后本次登录作废 */
    public void cancel(String ticket, Long userId) {
        String key = requireKey(ticket);
        HashOperations<String, String, String> hash = redisTemplate.opsForHash();
        String status = hash.get(key, FIELD_STATUS);
        if (status == null) {
            throw new BusinessException("二维码已过期，无需取消");
        }
        if (STATUS_CONFIRMED.equals(status)) {
            throw new BusinessException("该二维码已确认登录，无法取消");
        }
        if (STATUS_CANCELED.equals(status)) {
            throw new BusinessException("该二维码已取消，无需重复操作");
        }
        String scannerId = hash.get(key, FIELD_SCANNER_ID);
        if (scannerId != null && !scannerId.equals(String.valueOf(userId))) {
            throw new BusinessException(403, "只能取消本人扫描的登录请求");
        }
        hash.put(key, FIELD_STATUS, STATUS_CANCELED);
        redisTemplate.expire(key, EXPIRE_SECONDS, TimeUnit.SECONDS);
    }

    /** Web 端轮询扫码状态；已确认时签发 token 并一次性作废二维码 */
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

    private String requireKey(String ticket) {
        if (ticket == null || ticket.isBlank()) {
            throw new BusinessException("缺少二维码标识");
        }
        return KEY_PREFIX + ticket.trim();
    }
}
