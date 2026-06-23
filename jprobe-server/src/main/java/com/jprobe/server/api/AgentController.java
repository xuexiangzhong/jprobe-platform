package com.jprobe.server.api;

import com.jprobe.server.router.AgentRegistry;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
        List<Map<String, Object>> agents = agentRegistry.listAgentSummaries();
        return Map.of("agents", agents, "total", agents.size());
    }

    @GetMapping("/{agentId}/instances")
    public ResponseEntity<Map<String, Object>> listAgentInstances(@PathVariable("agentId") String agentId) {
        return agentRegistry.listAgentInstances(agentId)
                .map(instances -> ResponseEntity.ok(Map.of(
                        "agentId", agentId,
                        "instances", instances,
                        "total", instances.size())))
                .orElse(ResponseEntity.notFound().build());
    }
}
