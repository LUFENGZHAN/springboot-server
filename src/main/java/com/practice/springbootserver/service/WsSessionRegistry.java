package com.practice.springbootserver.service;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * WebSocket 会话注册表：tokenValue -> 连接集合
 * 用于踢人下线 / 禁用 / 重置密码时主动向对应设备推送 KICK_OUT 并断开连接，实现即时强制下线
 */
@Component
public class WsSessionRegistry {

    /** 握手成功后写入 WebSocketSession attributes 的 tokenValue key */
    public static final String ATTR_TOKEN = "tokenValue";
    /** 握手成功后写入 WebSocketSession attributes 的 loginId key */
    public static final String ATTR_LOGIN_ID = "loginId";

    private final ConcurrentHashMap<String, Set<WebSocketSession>> sessions = new ConcurrentHashMap<>();
    /** 已被踢下线的 token 短期黑名单：防止被踢 token 再次建立 WebSocket 连接 */
    private final ConcurrentHashMap<String, Long> kickedTokens = new ConcurrentHashMap<>();
    private static final long KICKED_TOKEN_TTL_MS = 24L * 60 * 60 * 1000;

    public void register(String tokenValue, WebSocketSession session) {
        sessions.computeIfAbsent(tokenValue, k -> new CopyOnWriteArraySet<>()).add(session);
    }

    public void remove(String tokenValue, WebSocketSession session) {
        if (tokenValue == null) {
            return;
        }
        Set<WebSocketSession> set = sessions.get(tokenValue);
        if (set == null) {
            return;
        }
        set.remove(session);
        if (set.isEmpty()) {
            sessions.remove(tokenValue, set);
        }
    }

    /** token 是否已被踢下线（短期缓存，过期后自动清理） */
    public boolean isTokenKicked(String tokenValue) {
        if (tokenValue == null || tokenValue.isBlank()) {
            return false;
        }
        Long expireAt = kickedTokens.get(tokenValue);
        if (expireAt == null) {
            return false;
        }
        if (expireAt < System.currentTimeMillis()) {
            kickedTokens.remove(tokenValue, expireAt);
            return false;
        }
        return true;
    }

    /** 向指定 token 的所有连接推送强制下线通知并主动断开（未连接时静默忽略） */
    public void pushKickOut(String tokenValue, String message) {
        if (tokenValue == null || tokenValue.isBlank()) {
            return;
        }
        kickedTokens.put(tokenValue, System.currentTimeMillis() + KICKED_TOKEN_TTL_MS);
        Set<WebSocketSession> set = sessions.remove(tokenValue);
        if (set == null || set.isEmpty()) {
            return;
        }
        String payload = buildKickMessage(message);
        for (WebSocketSession session : set) {
            sendAndClose(session, payload);
        }
    }

    /** 向指定账号的所有已连接设备推送强制下线通知（禁用 / 重置密码 / 删除用户等场景） */
    public void pushKickOutByLoginId(String loginId, String message) {
        if (loginId == null || loginId.isBlank()) {
            return;
        }
        List<String> matchedTokens = new ArrayList<>();
        for (Map.Entry<String, Set<WebSocketSession>> entry : sessions.entrySet()) {
            boolean matched = entry.getValue().stream().anyMatch(session -> {
                Object value = session.getAttributes().get(ATTR_LOGIN_ID);
                return value != null && loginId.equals(String.valueOf(value));
            });
            if (matched) {
                matchedTokens.add(entry.getKey());
            }
        }
        for (String token : matchedTokens) {
            pushKickOut(token, message);
        }
    }

    private static void sendAndClose(WebSocketSession session, String payload) {
        try {
            if (session.isOpen()) {
                synchronized (session) {
                    session.sendMessage(new TextMessage(payload));
                }
            }
        } catch (Exception ignored) {
            // 连接已断开时忽略，继续处理其他连接
        } finally {
            try {
                if (session.isOpen()) {
                    session.close(CloseStatus.POLICY_VIOLATION.withReason("KICK_OUT"));
                }
            } catch (Exception ignored) {
                // 关闭失败忽略
            }
        }
    }

    private static String buildKickMessage(String message) {
        String text = message == null || message.isBlank() ? "你已被强制下线，请重新登录" : message;
        String escaped = text.replace("\\", "\\\\").replace("\"", "\\\"");
        return "{\"type\":\"KICK_OUT\",\"message\":\"" + escaped + "\"}";
    }
}
