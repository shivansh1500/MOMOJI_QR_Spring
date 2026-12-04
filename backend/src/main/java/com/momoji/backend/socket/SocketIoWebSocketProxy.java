package com.momoji.backend.socket;

import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;

@Component
public class SocketIoWebSocketProxy implements WebSocketHandler, HandshakeInterceptor {

    private static final Logger log = LoggerFactory.getLogger(SocketIoWebSocketProxy.class);
    private static final String UPSTREAM_KEY = "upstreamSession";
    private static final String HEADERS_ATTR = "clientHeaders";

    private final SocketManager socketManager;
    private final StandardWebSocketClient wsClient = new StandardWebSocketClient();
    private final Map<String, WebSocketSession> upstreamSessions = new ConcurrentHashMap<>();
    private final Map<String, Queue<WebSocketMessage<?>>> pendingMessages = new ConcurrentHashMap<>();

    public SocketIoWebSocketProxy(SocketManager socketManager) {
        this.socketManager = socketManager;
    }

    @Override
    public boolean beforeHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Map<String, Object> attributes
    ) {
        WebSocketHttpHeaders forwardHeaders = new WebSocketHttpHeaders();
        List<String> cookies = request.getHeaders().get("Cookie");
        if (cookies != null && !cookies.isEmpty()) {
            forwardHeaders.put("Cookie", cookies);
        }
        List<String> origins = request.getHeaders().get("Origin");
        if (origins != null && !origins.isEmpty()) {
            forwardHeaders.put("Origin", origins);
        }
        attributes.put(HEADERS_ATTR, forwardHeaders);
        return true;
    }

    @Override
    public void afterHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Exception exception
    ) {
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession clientSession) throws Exception {
        URI clientUri = clientSession.getUri();
        String pathAndQuery = "/socket.io/";
        if (clientUri != null) {
            String path = clientUri.getRawPath();
            String query = clientUri.getRawQuery();
            pathAndQuery = (path != null && !path.isEmpty() ? path : "/socket.io/")
                    + (query != null && !query.isEmpty() ? "?" + query : "");
        }

        URI upstreamUri = URI.create("ws://127.0.0.1:" + socketManager.getPort() + pathAndQuery);
        WebSocketHttpHeaders headers = (WebSocketHttpHeaders) clientSession.getAttributes()
                .getOrDefault(HEADERS_ATTR, new WebSocketHttpHeaders());

        pendingMessages.put(clientSession.getId(), new ConcurrentLinkedQueue<>());

        WebSocketHandler upstreamHandler = new WebSocketHandler() {
            @Override
            public void afterConnectionEstablished(WebSocketSession upstream) throws Exception {
                upstreamSessions.put(clientSession.getId(), upstream);
                Queue<WebSocketMessage<?>> queue = pendingMessages.remove(clientSession.getId());
                if (queue != null) {
                    WebSocketMessage<?> msg;
                    while ((msg = queue.poll()) != null) {
                        upstream.sendMessage(msg);
                    }
                }
            }

            @Override
            public void handleMessage(WebSocketSession upstream, WebSocketMessage<?> message) throws Exception {
                if (clientSession.isOpen()) {
                    synchronized (clientSession) {
                        clientSession.sendMessage(message);
                    }
                }
            }

            @Override
            public void handleTransportError(WebSocketSession upstream, Throwable exception) throws Exception {
                log.debug("Upstream WebSocket error: {}", exception.getMessage());
                if (clientSession.isOpen()) {
                    clientSession.close(CloseStatus.SERVER_ERROR);
                }
            }

            @Override
            public void afterConnectionClosed(WebSocketSession upstream, CloseStatus closeStatus) throws Exception {
                upstreamSessions.remove(clientSession.getId());
                pendingMessages.remove(clientSession.getId());
                if (clientSession.isOpen()) {
                    clientSession.close(closeStatus);
                }
            }

            @Override
            public boolean supportsPartialMessages() {
                return false;
            }
        };

        WebSocketSession upstream = wsClient.execute(upstreamHandler, headers, upstreamUri)
                .get(5, TimeUnit.SECONDS);
        upstreamSessions.put(clientSession.getId(), upstream);
        clientSession.getAttributes().put(UPSTREAM_KEY, upstream);
    }

    @Override
    public void handleMessage(WebSocketSession clientSession, WebSocketMessage<?> message) throws Exception {
        WebSocketSession upstream = upstreamSessions.get(clientSession.getId());
        if (upstream != null && upstream.isOpen()) {
            synchronized (upstream) {
                if (message instanceof TextMessage tm) {
                    upstream.sendMessage(new TextMessage(tm.getPayload()));
                } else if (message instanceof BinaryMessage bm) {
                    upstream.sendMessage(new BinaryMessage(bm.getPayload()));
                }
            }
        } else {
            Queue<WebSocketMessage<?>> queue = pendingMessages.get(clientSession.getId());
            if (queue != null) {
                queue.add(message);
            }
        }
    }

    @Override
    public void handleTransportError(WebSocketSession clientSession, Throwable exception) throws Exception {
        log.debug("Client WebSocket error: {}", exception.getMessage());
        closeUpstream(clientSession);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession clientSession, CloseStatus closeStatus) throws Exception {
        closeUpstream(clientSession);
    }

    @Override
    public boolean supportsPartialMessages() {
        return false;
    }

    private void closeUpstream(WebSocketSession clientSession) {
        pendingMessages.remove(clientSession.getId());
        WebSocketSession upstream = upstreamSessions.remove(clientSession.getId());
        if (upstream != null && upstream.isOpen()) {
            try {
                upstream.close();
            } catch (Exception ignored) {
            }
        }
    }
}
