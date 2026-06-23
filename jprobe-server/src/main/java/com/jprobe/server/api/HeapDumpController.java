package com.jprobe.server.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.protocol.capability.CapabilityIds;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.protocol.capability.InvokeMode;
import com.jprobe.server.auth.CapabilityGuard;
import com.jprobe.server.orchestrator.CapabilityOrchestrator;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.Base64;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/instances/{instanceId}/dumps")
public class HeapDumpController {

    private static final int CHUNK_SIZE = 512 * 1024;

    private final CapabilityOrchestrator orchestrator;
    private final ObjectMapper objectMapper;

    public HeapDumpController(CapabilityOrchestrator orchestrator, ObjectMapper objectMapper) {
        this.orchestrator = orchestrator;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/{dumpId}")
    public void download(@PathVariable("instanceId") String instanceId,
                         @PathVariable("dumpId") String dumpId,
                         HttpServletResponse response) throws Exception {
        try {
            CapabilityRequest metaRequest = capabilityRequest(CapabilityIds.DUMP_HEAP_CHUNK, Map.of(
                    "dumpId", dumpId,
                    "offset", 0,
                    "length", 1
            ), 30_000);
            CapabilityResponse metaResponse = orchestrator.invoke(instanceId, metaRequest, "console");
            if (!"ok".equals(metaResponse.getStatus()) || metaResponse.getData() == null) {
                writeError(response, HttpStatus.NOT_FOUND,
                        metaResponse.getErrorMessage() != null ? metaResponse.getErrorMessage() : "Dump not found");
                return;
            }

            JsonNode meta = objectMapper.valueToTree(metaResponse.getData());
            String fileName = meta.path("fileName").asText("heap-" + dumpId + ".hprof");
            long totalSize = meta.path("totalSize").asLong(0);

            response.setStatus(HttpServletResponse.SC_OK);
            response.setContentType("application/octet-stream");
            response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");
            if (totalSize > 0) {
                response.setContentLengthLong(totalSize);
            }

            long offset = 0;
            while (true) {
                CapabilityRequest chunkRequest = capabilityRequest(CapabilityIds.DUMP_HEAP_CHUNK, Map.of(
                        "dumpId", dumpId,
                        "offset", offset,
                        "length", CHUNK_SIZE
                ), 120_000);
                CapabilityResponse chunkResponse = orchestrator.invoke(instanceId, chunkRequest, "console");
                if (!"ok".equals(chunkResponse.getStatus()) || chunkResponse.getData() == null) {
                    throw new IllegalStateException(chunkResponse.getErrorMessage() != null
                            ? chunkResponse.getErrorMessage() : "Chunk read failed");
                }
                JsonNode chunk = objectMapper.valueToTree(chunkResponse.getData());
                int length = chunk.path("length").asInt(0);
                if (length > 0) {
                    byte[] bytes = Base64.getDecoder().decode(chunk.path("contentBase64").asText(""));
                    response.getOutputStream().write(bytes);
                }
                offset += length;
                if (chunk.path("eof").asBoolean(false) || length == 0) {
                    break;
                }
            }
            response.flushBuffer();
        } catch (CapabilityGuard.CapabilityDeniedException e) {
            writeError(response, HttpStatus.FORBIDDEN, e.getMessage());
        } catch (CapabilityOrchestrator.InstanceNotFoundException e) {
            writeError(response, HttpStatus.NOT_FOUND, e.getMessage());
        } catch (CapabilityOrchestrator.AgentOfflineException e) {
            writeError(response, HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
        }
    }

    private CapabilityRequest capabilityRequest(String capabilityId, Map<String, Object> params, long timeoutMs) {
        CapabilityRequest request = new CapabilityRequest();
        request.setCapabilityId(capabilityId);
        request.setMode(InvokeMode.SYNC);
        request.setParams(objectMapper.valueToTree(params));
        request.setTimeoutMs(timeoutMs);
        return request;
    }

    private void writeError(HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.resetBuffer();
        response.setStatus(status.value());
        response.setContentType("application/json");
        response.getWriter().write(objectMapper.writeValueAsString(Map.of(
                "code", status.name(),
                "message", message
        )));
    }
}
