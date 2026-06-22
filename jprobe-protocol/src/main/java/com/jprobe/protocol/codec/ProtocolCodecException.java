package com.jprobe.protocol.codec;

/**
 * 协议编解码异常。
 */
public class ProtocolCodecException extends RuntimeException {

    public ProtocolCodecException(String message, Throwable cause) {
        super(message, cause);
    }
}
