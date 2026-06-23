package com.jprobe.probe.ipc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.core.util.Compat;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.protocol.codec.EnvelopeCodec;
import com.jprobe.protocol.message.Envelope;
import com.jprobe.protocol.message.EnvelopeBuilder;
import com.jprobe.protocol.message.MessageEndpoint;
import com.jprobe.protocol.message.MessageType;
import com.jprobe.probe.ProbeContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Probe 侧 IPC 服务，接收 Host Agent 转发的 Capability 请求。
 */
public class LocalChannelServer {

    private static final Logger log = LoggerFactory.getLogger(LocalChannelServer.class);

    private final ProbeContext probeContext;
    private final EnvelopeCodec codec;
    private final String pid;
    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "jprobe-ipc-server");
        t.setDaemon(true);
        return t;
    });

    private ServerSocket serverSocket;

    public LocalChannelServer(ProbeContext probeContext, String pid) {
        this.probeContext = probeContext;
        this.pid = pid;
        this.codec = new EnvelopeCodec(probeContext.getObjectMapper());
    }

    public int start() throws Exception {
        serverSocket = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        int port = serverSocket.getLocalPort();
        Path portFile = Paths.get(System.getProperty("java.io.tmpdir"), "jprobe-ipc-" + pid + ".port");
        Files.write(portFile, String.valueOf(port).getBytes(StandardCharsets.UTF_8));
        System.setProperty("jprobe.ipc.port", String.valueOf(port));
        System.setProperty("jprobe.loaded", "true");

        executor.submit(this::acceptLoop);
        log.info("Probe IPC server started on port {}, pid={}", port, pid);
        return port;
    }

    private void acceptLoop() {
        while (!serverSocket.isClosed()) {
            try {
                Socket socket = serverSocket.accept();
                executor.submit(() -> handleClient(socket));
            } catch (Exception e) {
                if (!serverSocket.isClosed()) {
                    log.warn("IPC accept failed: {}", e.getMessage());
                }
            }
        }
    }

    private void handleClient(Socket socket) {
        try {
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            BufferedWriter writer = new BufferedWriter(
                    new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));

            String line = reader.readLine();
            if (line == null || Compat.isBlank(line)) {
                return;
            }

            Envelope request = codec.decode(line);
            CapabilityRequest capabilityRequest = probeContext.getObjectMapper()
                    .convertValue(request.getPayload(), CapabilityRequest.class);
            if (capabilityRequest.getCapabilityId() == null && request.getPayload().has("capabilityId")) {
                capabilityRequest.setCapabilityId(request.getPayload().get("capabilityId").asText());
            }

            CapabilityResponse response = probeContext.getExecutor().execute(capabilityRequest);
            JsonNode payload = probeContext.getObjectMapper().valueToTree(response);
            Envelope responseEnvelope = EnvelopeBuilder.response(request, MessageEndpoint.PROBE, payload);

            writer.write(codec.encode(responseEnvelope));
            writer.write('\n');
            writer.flush();
        } catch (Exception e) {
            log.warn("IPC client handling failed: {}", e.getMessage());
        } finally {
            try {
                socket.close();
            } catch (Exception ignored) {
            }
        }
    }

    public void stop() {
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (Exception ignored) {
        }
        executor.shutdownNow();
    }
}
