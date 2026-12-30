package com.practice.springbootserver.service;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.session.SaTerminalInfo;
import cn.dev33.satoken.stp.StpUtil;
import com.practice.springbootserver.common.BusinessException;
import com.practice.springbootserver.dto.SessionVO;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * 会话管理：基于 Sa-Token 的账号会话（终端列表）实现在线会话查看与踢人下线，
 * 并在 Redis 保留登录历史，使被下线 / 退出 / 过期的设备仍可在离线设备列表中查看
 */
@Service
@RequiredArgsConstructor
public class OnlineSessionService {

    private final RefreshTokenService refreshTokenService;
    private final WsSessionRegistry wsSessionRegistry;
    private final StringRedisTemplate redisTemplate;

    private static final String KEY_IP = "ip";
    private static final String KEY_DEVICE = "device";
    private static final String KEY_USER_AGENT = "userAgent";
    private static final String KEY_LOGIN_AT = "loginAt";

    private static final String HISTORY_KEY_PREFIX = "practice:session:history:";
    /** 离线会话记录保留 30 天 */
    private static final long HISTORY_EXPIRE_SECONDS = 30L * 24 * 60 * 60;
    /** 每个账号最多保留的历史会话数（超出时清理最早登录的记录） */
    private static final int HISTORY_MAX_SIZE = 50;
    private static final String HISTORY_SEP = "\u001F";

    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.of("Asia/Shanghai"));

    /**
     * 登录成功后记录当前 token 会话的终端信息，并写入账号登录历史（供在线 / 离线设备列表展示）
     */
    public void recordLogin(HttpServletRequest request) {
        SaSession session = StpUtil.getTokenSession();
        String userAgent = request.getHeader("User-Agent");
        String ip = resolveIp(request);
        String device = resolveDeviceLabel(userAgent);
        long loginAt = System.currentTimeMillis();
        session.set(KEY_IP, ip);
        session.set(KEY_USER_AGENT, userAgent == null ? "" : userAgent);
        session.set(KEY_DEVICE, device);
        session.set(KEY_LOGIN_AT, loginAt);
        saveHistory(
                String.valueOf(StpUtil.getLoginId()),
                StpUtil.getTokenValue(),
                ip,
                userAgent == null ? "" : userAgent,
                device,
                loginAt
        );
    }

    /**
     * 当前账号全部设备：在线的 Sa-Token 会话 + Redis 中保留的离线历史会话
     */
    public List<SessionVO> listCurrentUserSessions() {
        String currentToken = StpUtil.getTokenValue();
        String loginId = String.valueOf(StpUtil.getLoginId());
        List<SaTerminalInfo> terminals = StpUtil.getTerminalListByLoginId(loginId);
        Map<String, HistoryRecord> history = loadHistory(loginId);
        Map<String, SessionVO> merged = new LinkedHashMap<>();
        Set<String> activeTokens = new HashSet<>();
        if (terminals != null) {
            for (SaTerminalInfo terminal : terminals) {
                String tokenValue = terminal.getTokenValue();
                if (tokenValue == null || tokenValue.isBlank() || findLoginId(tokenValue) == null) {
                    continue;
                }
                activeTokens.add(tokenValue);
                SaSession tokenSession = null;
                try {
                    tokenSession = StpUtil.getTokenSessionByToken(tokenValue);
                } catch (Exception ignored) {
                    // 会话已失效时忽略，继续处理其他会话
                }
                HistoryRecord stored = history.get(tokenValue);
                String userAgent = readString(tokenSession, KEY_USER_AGENT);
                if (userAgent.isBlank() && stored != null) {
                    userAgent = stored.userAgent();
                }
                // 每次按最新 UA 规则解析设备名称，规则更新后旧会话也能立即显示新名称
                String device = userAgent.isBlank()
                        ? readString(tokenSession, KEY_DEVICE)
                        : resolveDeviceLabel(userAgent);
                if (device.isBlank() && stored != null) {
                    device = stored.device();
                }
                if (device.isBlank()) {
                    device = "未知设备";
                }
                long loginAt = readLong(tokenSession, KEY_LOGIN_AT, stored != null ? stored.loginAt() : terminal.getCreateTime());
                String ip = readString(tokenSession, KEY_IP);
                if (ip.isBlank() && stored != null) {
                    ip = stored.ip();
                }
                if (stored == null) {
                    saveHistory(loginId, tokenValue, ip, userAgent, device, loginAt);
                }
                // 真实在线按 WebSocket 长连接判断：关闭页面断连后不再显示在线，当前请求会话视为在线
                boolean online = tokenValue.equals(currentToken) || wsSessionRegistry.isPresent(tokenValue);
                merged.put(tokenValue, new SessionVO(
                        tokenValue,
                        device,
                        ip,
                        userAgent,
                        TIME_FORMATTER.format(Instant.ofEpochMilli(loginAt)),
                        tokenValue.equals(currentToken),
                        online,
                        true
                ));
            }
        }
        for (HistoryRecord record : history.values()) {
            if (activeTokens.contains(record.tokenValue())) {
                continue;
            }
            String userAgent = record.userAgent();
            String device = userAgent.isBlank() ? record.device() : resolveDeviceLabel(userAgent);
            if (device.isBlank()) {
                device = "未知设备";
            }
            merged.put(record.tokenValue(), new SessionVO(
                    record.tokenValue(),
                    device,
                    record.ip(),
                    userAgent,
                    TIME_FORMATTER.format(Instant.ofEpochMilli(record.loginAt())),
                    false,
                    false,
                    false
            ));
        }
        List<SessionVO> result = new ArrayList<>(merged.values());
        result.sort(Comparator.comparing(SessionVO::online).reversed()
                .thenComparing(SessionVO::loginAt, Comparator.reverseOrder()));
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
        String targetUserId = String.valueOf(targetLoginId);
        if (targetDeviceType != null && !targetDeviceType.isBlank()) {
            refreshTokenService.revokeByDevice(targetUserId, targetDeviceType);
        } else {
            refreshTokenService.revoke(targetUserId);
        }
    }

    private void saveHistory(String userId, String tokenValue, String ip, String userAgent, String device, long loginAt) {
        if (userId == null || userId.isBlank() || tokenValue == null || tokenValue.isBlank()) {
            return;
        }
        String key = HISTORY_KEY_PREFIX + userId;
        HashOperations<String, String, String> hash = redisTemplate.opsForHash();
        String value = String.join(
                HISTORY_SEP,
                sanitize(ip),
                sanitize(userAgent),
                sanitize(device),
                String.valueOf(loginAt)
        );
        hash.put(key, tokenValue, value);
        redisTemplate.expire(key, HISTORY_EXPIRE_SECONDS, TimeUnit.SECONDS);
        Long size = hash.size(key);
        if (size != null && size > HISTORY_MAX_SIZE) {
            pruneHistory(key, hash, size);
        }
    }

    private void pruneHistory(String key, HashOperations<String, String, String> hash, long size) {
        Map<String, String> entries = hash.entries(key);
        List<Map.Entry<String, String>> list = new ArrayList<>(entries.entrySet());
        list.sort(Comparator.comparingLong(entry -> parseLoginAt(entry.getValue(), 0L)));
        Object[] expiredTokens = list.stream()
                .limit(size - HISTORY_MAX_SIZE)
                .map(Map.Entry::getKey)
                .toArray();
        if (expiredTokens.length > 0) {
            hash.delete(key, expiredTokens);
        }
    }

    private Map<String, HistoryRecord> loadHistory(String userId) {
        Map<String, HistoryRecord> result = new LinkedHashMap<>();
        HashOperations<String, String, String> hash = redisTemplate.opsForHash();
        Map<String, String> entries = hash.entries(HISTORY_KEY_PREFIX + userId);
        if (entries == null || entries.isEmpty()) {
            return result;
        }
        for (Map.Entry<String, String> entry : entries.entrySet()) {
            String tokenValue = entry.getKey();
            String raw = entry.getValue();
            if (tokenValue == null || tokenValue.isBlank() || raw == null || raw.isBlank()) {
                continue;
            }
            String[] parts = raw.split(HISTORY_SEP, -1);
            if (parts.length < 4) {
                continue;
            }
            result.put(tokenValue, new HistoryRecord(
                    tokenValue,
                    parts[0],
                    parts[1],
                    parts[2],
                    parseLoginAt(raw, 0L)
            ));
        }
        return result;
    }

    private static long parseLoginAt(String raw, long defaultValue) {
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        String[] parts = raw.split(HISTORY_SEP, -1);
        if (parts.length < 4) {
            return defaultValue;
        }
        try {
            return Long.parseLong(parts[3]);
        } catch (NumberFormatException ignored) {
            return defaultValue;
        }
    }

    private static String sanitize(String value) {
        if (value == null) {
            return "";
        }
        return value.replace(HISTORY_SEP, " ").replace("\r", " ").replace("\n", " ");
    }

    private record HistoryRecord(String tokenValue, String ip, String userAgent, String device, long loginAt) {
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
