package com.jprobe.server.api;

import com.jprobe.server.router.AgentRegistry;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/agents")
public class AgentController {

    private final AgentRegistry agentRegistry;

    public AgentController(AgentRegistry agentRegistry) {
        this.agentRegistry = agentRegistry;
    }

    @GetMapping
    public Map<String, Object> listAgents() {
        List<Map<String, Object>> agents = agentRegistry.listAgentViews();
        return Map.of("agents", agents, "total", agents.size());
    }
}
