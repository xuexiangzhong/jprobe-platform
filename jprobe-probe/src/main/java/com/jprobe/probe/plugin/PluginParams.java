package com.jprobe.probe.plugin;

import com.jprobe.protocol.capability.CapabilityRequest;

/**
 * 插件参数解析工具。
 */
public final class PluginParams {

    private PluginParams() {
    }

    public static String text(CapabilityRequest request, String key, String defaultValue) {
        if (request.getParams() != null && request.getParams().has(key)) {
            return request.getParams().get(key).asText(defaultValue);
        }
        return defaultValue;
    }

    public static int integer(CapabilityRequest request, String key, int defaultValue) {
        if (request.getParams() != null && request.getParams().has(key)) {
            return request.getParams().get(key).asInt(defaultValue);
        }
        return defaultValue;
    }

    public static long longValue(CapabilityRequest request, String key, long defaultValue) {
        if (request.getParams() != null && request.getParams().has(key)) {
            return request.getParams().get(key).asLong(defaultValue);
        }
        return defaultValue;
    }

    public static boolean bool(CapabilityRequest request, String key, boolean defaultValue) {
        if (request.getParams() != null && request.getParams().has(key)) {
            return request.getParams().get(key).asBoolean(defaultValue);
        }
        return defaultValue;
    }
}
