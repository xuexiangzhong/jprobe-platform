package com.jprobe.server.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.HashSet;
import java.util.Set;

@ConfigurationProperties(prefix = "jprobe.server")
public class JProbeServerProperties {

    /** 为空则开发模式不校验 Token */
    private String apiToken = "";

    private boolean allowL1 = true;

    private boolean allowL2 = false;

    private Set<String> l2Capabilities = new HashSet<>(Set.of(
            "hotswap.compile",
            "hotswap.redefine",
            "hotswap.retransform",
            "ognl.eval"
    ));

    private WebSocket websocket = new WebSocket();

    public String getApiToken() {
        return apiToken;
    }

    public void setApiToken(String apiToken) {
        this.apiToken = apiToken;
    }

    public boolean isAllowL1() {
        return allowL1;
    }

    public void setAllowL1(boolean allowL1) {
        this.allowL1 = allowL1;
    }

    public boolean isAllowL2() {
        return allowL2;
    }

    public void setAllowL2(boolean allowL2) {
        this.allowL2 = allowL2;
    }

    public Set<String> getL2Capabilities() {
        return l2Capabilities;
    }

    public void setL2Capabilities(Set<String> l2Capabilities) {
        this.l2Capabilities = l2Capabilities;
    }

    public WebSocket getWebsocket() {
        return websocket;
    }

    public void setWebsocket(WebSocket websocket) {
        this.websocket = websocket;
    }

    public static class WebSocket {
        private String agentPath = "/ws/agent";
        private long heartbeatIntervalMs = 30_000;
        /** 超过该时间未收到心跳则剔除 Agent，默认 3 倍心跳间隔 */
        private long heartbeatTimeoutMs = 90_000;
        private long heartbeatCheckIntervalMs = 10_000;

        public String getAgentPath() {
            return agentPath;
        }

        public void setAgentPath(String agentPath) {
            this.agentPath = agentPath;
        }

        public long getHeartbeatIntervalMs() {
            return heartbeatIntervalMs;
        }

        public void setHeartbeatIntervalMs(long heartbeatIntervalMs) {
            this.heartbeatIntervalMs = heartbeatIntervalMs;
        }

        public long getHeartbeatTimeoutMs() {
            return heartbeatTimeoutMs;
        }

        public void setHeartbeatTimeoutMs(long heartbeatTimeoutMs) {
            this.heartbeatTimeoutMs = heartbeatTimeoutMs;
        }

        public long getHeartbeatCheckIntervalMs() {
            return heartbeatCheckIntervalMs;
        }

        public void setHeartbeatCheckIntervalMs(long heartbeatCheckIntervalMs) {
            this.heartbeatCheckIntervalMs = heartbeatCheckIntervalMs;
        }
    }
}
