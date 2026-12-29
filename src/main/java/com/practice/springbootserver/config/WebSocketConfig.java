package com.practice.springbootserver.config;

import com.practice.springbootserver.websocket.KickWebSocketHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * WebSocket 配置：注册强制下线推送端点 /ws（连接时通过 query 参数 token 鉴权）
 */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final KickWebSocketHandler kickWebSocketHandler;

    public WebSocketConfig(KickWebSocketHandler kickWebSocketHandler) {
        this.kickWebSocketHandler = kickWebSocketHandler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(kickWebSocketHandler, "/ws").setAllowedOriginPatterns("*");
    }
}
