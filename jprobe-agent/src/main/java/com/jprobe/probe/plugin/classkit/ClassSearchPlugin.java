package com.jprobe.probe.plugin.classkit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.core.capability.CapabilityContext;
import com.jprobe.core.capability.CapabilityPlugin;
import com.jprobe.core.capability.CapabilityResponses;
import com.jprobe.core.classkit.ClassSearchService;
import com.jprobe.protocol.capability.CapabilityIds;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;

import java.util.Map;

/**
 * class.search 能力插件。
 */
public class ClassSearchPlugin implements CapabilityPlugin {

    private final ClassSearchService classSearchService = new ClassSearchService();
    private final ObjectMapper objectMapper;

    public ClassSearchPlugin(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String id() {
        return CapabilityIds.CLASS_SEARCH;
    }

    @Override
    public CapabilityResponse execute(CapabilityRequest request, CapabilityContext context) {
        try {
            String pattern = "";
            int limit = 100;
            if (request.getParams() != null) {
                if (request.getParams().has("pattern")) {
                    pattern = request.getParams().get("pattern").asText("");
                }
                if (request.getParams().has("limit")) {
                    limit = request.getParams().get("limit").asInt(100);
                }
            }
            var classes = classSearchService.search(context.getInstrumentation(), pattern, limit);
            return CapabilityResponses.ok(id(), Map.of("classes", classes, "count", classes.size()), objectMapper);
        } catch (Exception e) {
            return CapabilityResponses.error(id(), "CAPABILITY_FAILED", e.getMessage());
        }
    }
}
