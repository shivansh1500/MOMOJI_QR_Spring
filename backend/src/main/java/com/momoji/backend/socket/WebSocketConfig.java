package com.momoji.backend.socket;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final SocketIoWebSocketProxy socketIoWebSocketProxy;

    public WebSocketConfig(SocketIoWebSocketProxy socketIoWebSocketProxy) {
        this.socketIoWebSocketProxy = socketIoWebSocketProxy;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(socketIoWebSocketProxy, "/socket.io", "/socket.io/")
                .addInterceptors(socketIoWebSocketProxy)
                .setAllowedOriginPatterns("*");
    }
}
