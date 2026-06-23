package com.jprobe.core.util;

/**
 * 类名/方法名通配匹配（Arthas 风格 {@code com.example.*}）。
 */
public final class PatternMatcher {

    private PatternMatcher() {
    }

    public static boolean matches(String value, String pattern) {
        if (value == null || pattern == null || Compat.isBlank(pattern) || "*".equals(pattern)) {
            return true;
        }
        if (pattern.contains("*")) {
            return value.matches(toRegex(pattern));
        }
        return value.equals(pattern) || value.endsWith("." + pattern);
    }

    public static String toRegex(String pattern) {
        return pattern.replace(".", "\\.").replace("*", ".*");
    }
}
