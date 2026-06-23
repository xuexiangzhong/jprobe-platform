package com.jprobe.protocol.command;

/**
 * 交互通道：标识指令发生在哪条链路上。
 */
public enum InteractionChannel {

    /** Agent WebSocket（/ws/agent） */
    AGENT_WS,

    /** Console WebSocket（/ws/console） */
    CONSOLE_WS,

    /** WebSocket 传输层（ping/pong） */
    TRANSPORT,

    /** 诊断能力（Server → Agent → Probe，payload.capabilityId） */
    DIAGNOSTIC,

    /** Server REST API（Console 调用，Server 再转发 Agent） */
    REST
}
