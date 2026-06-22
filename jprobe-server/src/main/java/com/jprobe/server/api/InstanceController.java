package com.jprobe.server.api;

import com.jprobe.protocol.agent.AgentRegistration;
import com.jprobe.server.router.AgentRegistry;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/instances")
public class InstanceController {

    private final AgentRegistry agentRegistry;

    public InstanceController(AgentRegistry agentRegistry) {
        this.agentRegistry = agentRegistry;
    }

    @GetMapping
    public Map<String, Object> listInstances() {
        List<Map<String, Object>> instances = agentRegistry.listInstanceViews();
        return Map.of("instances", instances, "total", instances.size());
    }
}
