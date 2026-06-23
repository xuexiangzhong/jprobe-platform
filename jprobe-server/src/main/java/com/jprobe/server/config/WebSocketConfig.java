package com.jprobe.server.config;

import com.jprobe.server.auth.ConsoleAuthHandshakeInterceptor;
import com.jprobe.server.ws.AgentWsHandler;
import com.jprobe.server.ws.ConsoleWsHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.standard.ServletServerContainerFactoryBean;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final AgentWsHandler agentWsHandler;
    private final ConsoleWsHandler consoleWsHandler;
    private final ConsoleAuthHandshakeInterceptor consoleAuthHandshakeInterceptor;

    public WebSocketConfig(AgentWsHandler agentWsHandler,
                           ConsoleWsHandler consoleWsHandler,
                           ConsoleAuthHandshakeInterceptor consoleAuthHandshakeInterceptor) {
        this.agentWsHandler = agentWsHandler;
        this.consoleWsHandler = consoleWsHandler;
        this.consoleAuthHandshakeInterceptor = consoleAuthHandshakeInterceptor;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(agentWsHandler, "/ws/agent")
                .setAllowedOrigins("*");
        registry.addHandler(consoleWsHandler, "/ws/console")
                .addInterceptors(consoleAuthHandshakeInterceptor)
                .setAllowedOrigins("*");
    }

    @Bean
    public ServletServerContainerFactoryBean createWebSocketContainer() {
        ServletServerContainerFactoryBean container = new ServletServerContainerFactoryBean();
        container.setMaxTextMessageBufferSize(1024 * 1024);
        container.setMaxBinaryMessageBufferSize(1024 * 1024);
        return container;
    }
}
