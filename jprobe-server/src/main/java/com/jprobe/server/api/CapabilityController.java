package com.jprobe.server.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.protocol.capability.InvokeMode;
import com.jprobe.server.auth.CapabilityGuard;
import com.jprobe.server.orchestrator.CapabilityOrchestrator;
import com.jprobe.server.router.AgentCommandSender;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.concurrent.TimeoutException;

@RestController
@RequestMapping("/api/v1/instances/{instanceId}/capabilities")
public class CapabilityController {

    private final CapabilityOrchestrator orchestrator;
    private final ObjectMapper objectMapper;

    public CapabilityController(CapabilityOrchestrator orchestrator, ObjectMapper objectMapper) {
        this.orchestrator = orchestrator;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/{capabilityId}/invoke")
    public ResponseEntity<?> invoke(@PathVariable("instanceId") String instanceId,
                                    @PathVariable("capabilityId") String capabilityId,
                                    @RequestBody(required = false) Map<String, Object> body) {
        try {
            CapabilityRequest request = new CapabilityRequest();
            request.setCapabilityId(capabilityId);
            request.setMode(InvokeMode.SYNC);
            if (body != null) {
                if (body.get("params") instanceof Map<?, ?> params) {
                    request.setParams(toJsonNode(params));
                }
                if (body.get("timeoutMs") instanceof Number timeout) {
                    request.setTimeoutMs(timeout.longValue());
                }
            }
            if (request.getTimeoutMs() <= 0) {
                request.setTimeoutMs(30_000);
            }

            CapabilityResponse response = orchestrator.invoke(instanceId, request, "console");
            return ResponseEntity.ok(response);
        } catch (CapabilityGuard.CapabilityDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("code", "CAPABILITY_DENIED", "message", e.getMessage()));
        } catch (CapabilityOrchestrator.InstanceNotFoundException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("code", "INSTANCE_NOT_FOUND", "message", e.getMessage()));
        } catch (CapabilityOrchestrator.AgentOfflineException e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("code", "AGENT_OFFLINE", "message", e.getMessage()));
        } catch (AgentCommandSender.AgentCommandException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of("code", e.getCode(), "message", e.getMessage()));
        } catch (TimeoutException e) {
            return ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT)
                    .body(Map.of("code", "CAPABILITY_TIMEOUT", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("code", "CAPABILITY_FAILED", "message", e.getMessage()));
        }
    }

    private JsonNode toJsonNode(Map<?, ?> params) {
        return objectMapper.valueToTree(params);
    }
}
