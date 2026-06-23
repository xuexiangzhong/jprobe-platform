package com.jprobe.server.router;

import com.jprobe.server.auth.JProbeServerProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 定期检查 Agent 心跳，超时则从注册表剔除并关闭连接。
 */
@Component
public class AgentHeartbeatMonitor {

    private static final Logger log = LoggerFactory.getLogger(AgentHeartbeatMonitor.class);

    private final AgentRegistry agentRegistry;
    private final JProbeServerProperties properties;

    public AgentHeartbeatMonitor(AgentRegistry agentRegistry, JProbeServerProperties properties) {
        this.agentRegistry = agentRegistry;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${jprobe.server.websocket.heartbeat-check-interval-ms:10000}")
    public void checkStaleAgents() {
        long timeoutMs = properties.getWebsocket().getHeartbeatTimeoutMs();
        List<String> evicted = agentRegistry.evictStale(timeoutMs);
        for (String agentId : evicted) {
            log.warn("Agent evicted due to heartbeat timeout ({} ms): {}", timeoutMs, agentId);
        }
    }
}
