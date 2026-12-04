package com.momoji.backend.socket;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SocketIoProxyFilter extends OncePerRequestFilter {

    private final SocketManager socketManager;

    public SocketIoProxyFilter(SocketManager socketManager) {
        this.socketManager = socketManager;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri == null || !uri.startsWith("/socket.io")) {
            return true;
        }
        String upgrade = request.getHeader("Upgrade");
        return upgrade != null && "websocket".equalsIgnoreCase(upgrade);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        applyCorsHeaders(request, response);

        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            response.setStatus(HttpServletResponse.SC_NO_CONTENT);
            return;
        }

        StringBuilder targetUrl = new StringBuilder("http://127.0.0.1:")
                .append(socketManager.getPort())
                .append(request.getRequestURI());
        if (request.getQueryString() != null && !request.getQueryString().isEmpty()) {
            targetUrl.append("?").append(request.getQueryString());
        }

        HttpURLConnection conn = (HttpURLConnection) URI.create(targetUrl.toString()).toURL().openConnection();
        conn.setRequestMethod(request.getMethod());
        conn.setDoInput(true);
        conn.setInstanceFollowRedirects(false);

        Enumeration<String> headerNames = request.getHeaderNames();
        while (headerNames.hasMoreElements()) {
            String name = headerNames.nextElement();
            if ("host".equalsIgnoreCase(name) || "content-length".equalsIgnoreCase(name)
                    || "connection".equalsIgnoreCase(name)) {
                continue;
            }
            for (String val : Collections.list(request.getHeaders(name))) {
                conn.addRequestProperty(name, val);
            }
        }

        if ("POST".equalsIgnoreCase(request.getMethod()) || "PUT".equalsIgnoreCase(request.getMethod())) {
            conn.setDoOutput(true);
            try (InputStream reqIn = request.getInputStream(); OutputStream out = conn.getOutputStream()) {
                reqIn.transferTo(out);
            }
        }

        int status = conn.getResponseCode();
        response.setStatus(status);

        for (Map.Entry<String, List<String>> entry : conn.getHeaderFields().entrySet()) {
            String key = entry.getKey();
            if (key == null) continue;
            String lower = key.toLowerCase();
            if (lower.startsWith("access-control-") || lower.equals("transfer-encoding")
                    || lower.equals("connection") || lower.equals("content-length")) {
                continue;
            }
            for (String val : entry.getValue()) {
                response.addHeader(key, val);
            }
        }

        InputStream respStream = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
        if (respStream != null) {
            try (respStream; OutputStream out = response.getOutputStream()) {
                respStream.transferTo(out);
            }
        }
    }

    private void applyCorsHeaders(HttpServletRequest request, HttpServletResponse response) {
        String origin = request.getHeader("Origin");
        if (origin != null && !origin.isBlank()) {
            response.setHeader("Access-Control-Allow-Origin", origin);
            response.setHeader("Vary", "Origin");
        } else {
            response.setHeader("Access-Control-Allow-Origin", "*");
        }
        response.setHeader("Access-Control-Allow-Credentials", "true");
        response.setHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        response.setHeader("Access-Control-Allow-Headers", "Content-Type, Authorization, Cookie");
    }
}
