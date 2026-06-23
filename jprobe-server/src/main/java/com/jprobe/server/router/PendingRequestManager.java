package com.jprobe.server.router;

import com.jprobe.protocol.message.Envelope;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 等待 Agent/Probe 异步响应的请求管理器。
 */
public class PendingRequestManager {

    private final Map<String, CompletableFuture<Envelope>> pending = new ConcurrentHashMap<>();

    public CompletableFuture<Envelope> register(String requestId) {
        CompletableFuture<Envelope> future = new CompletableFuture<>();
        pending.put(requestId, future);
        return future;
    }

    public void complete(Envelope response) {
        if (response.getCorrelationId() == null) {
            return;
        }
        CompletableFuture<Envelope> future = pending.remove(response.getCorrelationId());
        if (future != null) {
            future.complete(response);
        }
    }

    public void fail(String requestId, Throwable error) {
        CompletableFuture<Envelope> future = pending.remove(requestId);
        if (future != null) {
            future.completeExceptionally(error);
        }
    }

    public Envelope await(String requestId, CompletableFuture<Envelope> future, long timeoutMs) throws Exception {
        try {
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            pending.remove(requestId);
            future.cancel(true);
            throw new TimeoutException("Request timed out after " + timeoutMs + "ms");
        }
    }
}
