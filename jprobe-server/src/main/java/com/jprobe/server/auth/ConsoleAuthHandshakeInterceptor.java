package com.jprobe.server.auth;

import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

@Component
public class ConsoleAuthHandshakeInterceptor implements HandshakeInterceptor {

    private final JProbeServerProperties properties;

    public ConsoleAuthHandshakeInterceptor(JProbeServerProperties properties) {
        this.properties = properties;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        String configured = properties.getApiToken();
        if (configured == null || configured.isBlank()) {
            return true;
        }
        if (request instanceof ServletServerHttpRequest servletRequest) {
            String token = servletRequest.getServletRequest().getParameter("token");
            if (token == null) {
                token = ApiTokenFilter.extractToken(servletRequest.getServletRequest());
            }
            return configured.equals(token);
        }
        return false;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                              WebSocketHandler wsHandler, Exception exception) {
    }
}
