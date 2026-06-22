package com.jprobe.server.config;

import com.jprobe.server.router.AgentRegistry;
import com.jprobe.server.router.PendingRequestManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ServerBeansConfig {

    @Bean
    public AgentRegistry agentRegistry() {
        return new AgentRegistry();
    }

    @Bean
    public PendingRequestManager pendingRequestManager() {
        return new PendingRequestManager();
    }
}
