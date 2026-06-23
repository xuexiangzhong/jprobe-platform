package com.jprobe.server.ws;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 对同一 WebSocket 会话的发送做串行化。
 * Tomcat 不允许在 TEXT_PARTIAL_WRITING 状态下再次 sendMessage，并行 capability 调用会触发该错误。
 */
@Component
public class WebSocketSendCoordinator {

    private final ConcurrentHashMap<String, Object> locks = new ConcurrentHashMap<>();

    public void sendMessage(WebSocketSession session, TextMessage message) throws IOException {
        if (session == null || !session.isOpen()) {
            return;
        }
        Object lock = locks.computeIfAbsent(session.getId(), id -> new Object());
        synchronized (lock) {
            if (!session.isOpen()) {
                return;
            }
            session.sendMessage(message);
        }
    }

    public void sendText(WebSocketSession session, String text) throws IOException {
        sendMessage(session, new TextMessage(text));
    }

    public void removeSession(WebSocketSession session) {
        if (session != null) {
            locks.remove(session.getId());
        }
    }
}
