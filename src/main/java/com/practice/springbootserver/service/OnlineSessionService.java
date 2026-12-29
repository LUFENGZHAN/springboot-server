package com.practice.springbootserver.service;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.session.SaTerminalInfo;
import cn.dev33.satoken.stp.StpUtil;
import com.practice.springbootserver.common.BusinessException;
import com.practice.springbootserver.dto.SessionVO;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 在线会话管理：基于 Sa-Token 的账号会话（终端列表）实现多端会话查看与踢人下线
 */
@Service
@RequiredArgsConstructor
public class OnlineSessionService {

    private final RefreshTokenService refreshTokenService;
    private final WsSessionRegistry wsSessionRegistry;

    private static final String KEY_IP = "ip";
    private static final String KEY_DEVICE = "device";
    private static final String KEY_USER_AGENT = "userAgent";
    private static final String KEY_LOGIN_AT = "loginAt";

    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.of("Asia/Shanghai"));

    /**
     * 登录成功后记录当前 token 会话的终端信息，供在线会话列表展示
     */
    public void recordLogin(HttpServletRequest request) {
        SaSession session = StpUtil.getTokenSession();
        String userAgent = request.getHeader("User-Agent");
        session.set(KEY_IP, resolveIp(request));
        session.set(KEY_USER_AGENT, userAgent == null ? "" : userAgent);
        session.set(KEY_DEVICE, resolveDeviceLabel(userAgent));
        session.set(KEY_LOGIN_AT, System.currentTimeMillis());
    }

    /**
     * 当前账号所有在线会话
     */
    public List<SessionVO> listCurrentUserSessions() {
        String currentToken = StpUtil.getTokenValue();
        Object loginId = StpUtil.getLoginId();
        List<SaTerminalInfo> terminals = StpUtil.getTerminalListByLoginId(loginId);
        List<SessionVO> result = new ArrayList<>();
        if (terminals == null) {
            return result;
        }
        for (SaTerminalInfo terminal : terminals) {
            String tokenValue = terminal.getTokenValue();
            if (tokenValue == null || tokenValue.isBlank() || findLoginId(tokenValue) == null) {
                continue;
            }
            SaSession tokenSession = null;
            try {
                tokenSession = StpUtil.getTokenSessionByToken(tokenValue);
            } catch (Exception ignored) {
                // 会话已失效时忽略，继续处理其他会话
            }
            String userAgent = readString(tokenSession, KEY_USER_AGENT);
            // 每次按最新 UA 规则解析设备名称，规则更新后旧会话也能立即显示新名称
            String device = userAgent.isBlank()
                    ? readString(tokenSession, KEY_DEVICE)
                    : resolveDeviceLabel(userAgent);
            if (device.isEmpty()) {
                device = "未知设备";
            }
            long loginAt = readLong(tokenSession, KEY_LOGIN_AT, terminal.getCreateTime());
            result.add(new SessionVO(
                    tokenValue,
                    device,
                    readString(tokenSession, KEY_IP),
                    userAgent,
                    TIME_FORMATTER.format(Instant.ofEpochMilli(loginAt)),
                    tokenValue.equals(currentToken)
            ));
        }
        result.sort(Comparator.comparing(SessionVO::loginAt).reversed());
        return result;
    }

    /**
     * 踢指定会话下线（只能操作当前账号自己的会话）
     */
    public void kickout(String tokenValue) {
        if (tokenValue == null || tokenValue.isBlank()) {
            throw new BusinessException("缺少要踢下线的会话标识");
        }
        if (tokenValue.equals(StpUtil.getTokenValue())) {
            throw new BusinessException("不能踢出当前登录的会话，请使用退出登录");
        }
        Object targetLoginId = findLoginId(tokenValue);
        if (targetLoginId == null) {
            throw new BusinessException("该会话已失效，无需重复操作");
        }
        if (!String.valueOf(targetLoginId).equals(String.valueOf(StpUtil.getLoginId()))) {
            throw new BusinessException(HttpStatus.FORBIDDEN.value(), "无权操作该会话");
        }
        // 踢人前先取出目标会话的设备类型，仅吊销该端刷新凭证，不影响其他在线端
        String targetDeviceType = findDeviceType(String.valueOf(targetLoginId), tokenValue);
        StpUtil.kickoutByTokenValue(tokenValue);
        // 若目标设备正保持 WebSocket 连接，立即推送 KICK_OUT 通知并断开，实现即时强制下线
        wsSessionRegistry.pushKickOut(tokenValue, "你已被其他设备下线，请重新登录");
        // 被踢下线的端不得再用 refreshToken 静默恢复
        Long targetUserId = parseUserId(targetLoginId);
        if (targetUserId != null) {
            if (targetDeviceType != null && !targetDeviceType.isBlank()) {
                refreshTokenService.revokeByDevice(targetUserId, targetDeviceType);
            } else {
                refreshTokenService.revoke(targetUserId);
            }
        }
    }

    private static Long parseUserId(Object loginId) {
        if (loginId instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(loginId));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String findDeviceType(String loginId, String tokenValue) {
        List<SaTerminalInfo> terminals = StpUtil.getTerminalListByLoginId(loginId);
        if (terminals == null) {
            return null;
        }
        for (SaTerminalInfo terminal : terminals) {
            if (tokenValue.equals(terminal.getTokenValue())) {
                return terminal.getDeviceType();
            }
        }
        return null;
    }

    private Object findLoginId(String tokenValue) {
        try {
            return StpUtil.getLoginIdByToken(tokenValue);
        } catch (NotLoginException e) {
            return null;
        }
    }

    private static String readString(SaSession session, String key) {
        if (session == null) {
            return "";
        }
        Object value = session.get(key);
        return value == null ? "" : String.valueOf(value);
    }

    private static long readLong(SaSession session, String key, long defaultValue) {
        if (session == null) {
            return defaultValue;
        }
        Object value = session.get(key);
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text) {
            try {
                return Long.parseLong(text);
            } catch (NumberFormatException ignored) {
                return defaultValue;
            }
        }
        return defaultValue;
    }

    public static String resolveIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr() == null ? "" : request.getRemoteAddr();
    }

    public static String resolveDeviceType(String userAgent) {
        if (userAgent == null) {
            return "PC";
        }
        String ua = userAgent.toLowerCase();
        if (ua.contains("android") || ua.contains("iphone") || ua.contains("ipad") || ua.contains("mobile")) {
            return "H5";
        }
        return "PC";
    }

    public static String resolveDeviceLabel(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return "未知设备";
        }
        String ua = userAgent.toLowerCase();

        String os;
        if (ua.contains("windows")) {
            os = "Windows";
        } else if (ua.contains("android")) {
            os = "Android";
        } else if (ua.contains("iphone") || ua.contains("ipad") || ua.contains("ios")) {
            os = "iOS";
        } else if (ua.contains("mac os") || ua.contains("macintosh")) {
            os = "macOS";
        } else if (ua.contains("linux")) {
            os = "Linux";
        } else {
            os = "未知系统";
        }

        String browser;
        if (ua.contains("practiceapp")) {
            browser = "Practice App";
        } else if (ua.contains("edg/")) {
            browser = "Edge";
        } else if (ua.contains("opr/") || ua.contains("opera")) {
            browser = "Opera";
        } else if (ua.contains("chrome/")) {
            browser = "Chrome";
        } else if (ua.contains("firefox/")) {
            browser = "Firefox";
        } else if (ua.contains("safari/")) {
            browser = "Safari";
        } else {
            browser = "未知浏览器";
        }

        return browser + " · " + os;
    }
}
