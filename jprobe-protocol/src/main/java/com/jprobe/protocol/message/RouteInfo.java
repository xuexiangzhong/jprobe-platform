package com.jprobe.protocol.message;

/**
 * 路由信息，用于跨组件转发。
 */
public class RouteInfo {

    private String agentId;
    private String instanceId;
    private String sessionId;

    public RouteInfo() {
    }

    public RouteInfo(String agentId, String instanceId, String sessionId) {
        this.agentId = agentId;
        this.instanceId = instanceId;
        this.sessionId = sessionId;
    }

    public String getAgentId() {
        return agentId;
    }

    public void setAgentId(String agentId) {
        this.agentId = agentId;
    }

    public String getInstanceId() {
        return instanceId;
    }

    public void setInstanceId(String instanceId) {
        this.instanceId = instanceId;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }
}
