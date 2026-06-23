package com.jprobe.agent.ipc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.core.util.Compat;
import com.jprobe.protocol.codec.EnvelopeCodec;
import com.jprobe.protocol.message.Envelope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Host Agent 侧 IPC 客户端，转发 Capability 请求到目标 Probe。
 */
public class LocalChannelClient {

    private static final Logger log = LoggerFactory.getLogger(LocalChannelClient.class);

    private final int port;
    private final EnvelopeCodec codec;

    public LocalChannelClient(int port, ObjectMapper objectMapper) {
        this.port = port;
        this.codec = new EnvelopeCodec(objectMapper);
    }

    public Envelope invoke(Envelope request, long timeoutMs) throws Exception {
        Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress("127.0.0.1", port), (int) Math.min(timeoutMs, 10_000));
            socket.setSoTimeout((int) timeoutMs);

            BufferedWriter writer = new BufferedWriter(
                    new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
            writer.write(codec.encode(request));
            writer.write('\n');
            writer.flush();

            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            String line = reader.readLine();
            if (line == null || Compat.isBlank(line)) {
                throw new IllegalStateException("Empty IPC response from port " + port);
            }
            return codec.decode(line);
        } catch (Exception e) {
            log.warn("IPC invoke failed on port {}: {}", port, e.getMessage());
            throw e;
        } finally {
            try {
                socket.close();
            } catch (Exception ignored) {
            }
        }
    }
}
