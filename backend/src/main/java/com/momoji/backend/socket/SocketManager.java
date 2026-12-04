package com.momoji.backend.socket;

import com.corundumstudio.socketio.Configuration;
import com.corundumstudio.socketio.SocketIOClient;
import com.corundumstudio.socketio.SocketIOServer;
import com.corundumstudio.socketio.protocol.JacksonJsonSupport;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.momoji.backend.config.AppProperties;
import com.momoji.backend.security.AdminPrincipal;
import com.momoji.backend.security.JwtService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.HashMap;
import java.util.Map;

@Component
public class SocketManager {

    private static final Logger log = LoggerFactory.getLogger(SocketManager.class);
    public static final String ADMIN_ROOM = "admin-room";

    private final AppProperties appProperties;
    private final JwtService jwtService;
    private SocketIOServer server;
    private int boundPort;

    public SocketManager(AppProperties appProperties, JwtService jwtService) {
        this.appProperties = appProperties;
        this.jwtService = jwtService;
    }

    @PostConstruct
    public void start() {
        this.boundPort = findAvailablePort(appProperties.getSocketio().getPort());

        Configuration config = new Configuration();
        config.setHostname("127.0.0.1");
        config.setPort(this.boundPort);
        config.setOrigin(null);
        config.setAllowCustomRequests(true);
        config.setRandomSession(true);
        config.setJsonSupport(new JacksonJsonSupport(new JavaTimeModule()) {
            @Override
            protected void init(ObjectMapper objectMapper) {
                super.init(objectMapper);
                objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
            }
        });

        this.server = new SocketIOServer(config);

        this.server.addConnectListener(client -> {
            authenticateClient(client);
            boolean isAdmin = Boolean.TRUE.equals(client.get("isAdmin"));
            if (isAdmin) {
                client.joinRoom(ADMIN_ROOM);
                log.info("Socket admin connected: {}", client.getSessionId());
            } else {
                log.info("Socket customer/guest connected: {}", client.getSessionId());
            }
        });

        this.server.addDisconnectListener(client ->
                log.info("Socket disconnected: {}", client.getSessionId())
        );

        this.server.start();
        log.info("Netty Socket.IO internal server started on 127.0.0.1:{}", this.boundPort);
    }

    @PreDestroy
    public void stop() {
        if (this.server != null) {
            this.server.stop();
        }
    }

    public int getPort() {
        return boundPort;
    }

    public void emitToAdmin(String event, Object payload) {
        if (server != null) {
            server.getRoomOperations(ADMIN_ROOM).sendEvent(event, payload);
        }
    }

    private void authenticateClient(SocketIOClient client) {
        String cookieHeader = client.getHandshakeData().getHttpHeaders().get("Cookie");
        Map<String, String> cookies = parseCookies(cookieHeader);
        String token = cookies.get("token");

        if (token == null || token.isBlank()) {
            client.set("isAdmin", false);
            return;
        }

        try {
            AdminPrincipal principal = jwtService.verifyToken(token);
            client.set("isAdmin", true);
            client.set("adminData", principal);
        } catch (Exception ex) {
            client.set("isAdmin", false);
        }
    }

    private Map<String, String> parseCookies(String cookieStr) {
        Map<String, String> cookies = new HashMap<>();
        if (cookieStr == null || cookieStr.isBlank()) {
            return cookies;
        }
        for (String part : cookieStr.split(";")) {
            int idx = part.indexOf('=');
            if (idx > 0) {
                String key = part.substring(0, idx).trim();
                String value = part.substring(idx + 1).trim();
                if (!key.isEmpty()) {
                    cookies.put(key, value);
                }
            }
        }
        return cookies;
    }

    private int findAvailablePort(int preferredPort) {
        try (ServerSocket ss = new ServerSocket(preferredPort)) {
            ss.setReuseAddress(true);
            return preferredPort;
        } catch (IOException ex) {
            try (ServerSocket ss = new ServerSocket(0)) {
                ss.setReuseAddress(true);
                return ss.getLocalPort();
            } catch (IOException e) {
                throw new IllegalStateException("Could not find an available port for Socket.IO", e);
            }
        }
    }
}
