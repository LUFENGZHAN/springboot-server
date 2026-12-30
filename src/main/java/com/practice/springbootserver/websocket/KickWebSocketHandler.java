package com.practice.springbootserver.websocket;

import cn.dev33.satoken.stp.StpUtil;
import com.practice.springbootserver.service.WsSessionRegistry;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/**
 * 强制下线推送端点 /ws?token=xxx：
 * 握手时校验 Sa-Token 有效并绑定 tokenValue / loginId，
 * 之后该 token 被踢下线（或账号被禁用 / 重置密码 / 删除）时由服务端主动推送 KICK_OUT 并关闭连接
 */
@Component
public class KickWebSocketHandler extends TextWebSocketHandler {

    private final WsSessionRegistry registry;

    public KickWebSocketHandler(WsSessionRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String token = extractToken(session.getUri());
        if (token == null || token.isBlank() || registry.isTokenKicked(token)) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("UNAUTHORIZED"));
            return;
        }
        Object loginId = resolveLoginId(token);
        if (loginId == null) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("UNAUTHORIZED"));
            return;
        }
        session.getAttributes().put(WsSessionRegistry.ATTR_TOKEN, token);
        session.getAttributes().put(WsSessionRegistry.ATTR_LOGIN_ID, String.valueOf(loginId));
        registry.register(token, session);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String payload = message.getPayload();
        // 客户端业务心跳（浏览器 WebSocket 无法发送 ping 帧，用文本 PING/PONG 保活）
        if (payload != null && payload.contains("\"PING\"")) {
            Object token = session.getAttributes().get(WsSessionRegistry.ATTR_TOKEN);
            if (token != null) {
                registry.touchPresence(String.valueOf(token));
            }
            synchronized (session) {
                if (session.isOpen()) {
                    session.sendMessage(new TextMessage("{\"type\":\"PONG\"}"));
                }
            }
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        removeSession(session);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        removeSession(session);
    }

    private void removeSession(WebSocketSession session) {
        Object token = session.getAttributes().get(WsSessionRegistry.ATTR_TOKEN);
        if (token != null) {
            registry.remove(String.valueOf(token), session);
        }
    }

    /** token 有效（未过期 / 未被踢 / 未注销）时返回 loginId，否则返回 null */
    private static Object resolveLoginId(String token) {
        try {
            return StpUtil.getLoginIdByToken(token);
        } catch (Exception e) {
            return null;
        }
    }

    private static String extractToken(URI uri) {
        if (uri == null || uri.getQuery() == null) {
            return null;
        }
        for (String pair : uri.getQuery().split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0 && "token".equals(pair.substring(0, idx))) {
                return URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }
}
