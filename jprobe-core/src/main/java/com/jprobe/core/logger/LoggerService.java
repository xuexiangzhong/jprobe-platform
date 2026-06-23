package com.jprobe.core.logger;

import com.jprobe.core.util.Compat;
import com.jprobe.core.util.Maps;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Logger 列表（Logback / Log4j2 反射探测）。
 */
public class LoggerService {

    public Map<String, Object> listLoggers() {
        List<Map<String, Object>> loggers = new ArrayList<>();
        loggers.addAll(detectLogback());
        if (loggers.isEmpty()) {
            loggers.addAll(detectLog4j2());
        }
        return Maps.of("loggers", loggers, "count", loggers.size(), "framework", detectFramework());
    }

    private String detectFramework() {
        if (!detectLogback().isEmpty()) {
            return "logback";
        }
        if (!detectLog4j2().isEmpty()) {
            return "log4j2";
        }
        return "unknown";
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> detectLogback() {
        List<Map<String, Object>> result = new ArrayList<>();
        try {
            Class<?> factoryClass = Class.forName("org.slf4j.LoggerFactory");
            Object iLoggerFactory = factoryClass.getMethod("getILoggerFactory").invoke(null);
            if (iLoggerFactory == null) {
                return result;
            }
            Class<?> loggerContextClass = Class.forName("ch.qos.logback.classic.LoggerContext");
            if (!loggerContextClass.isInstance(iLoggerFactory)) {
                return result;
            }
            Iterable<Object> loggers = (Iterable<Object>) iLoggerFactory.getClass()
                    .getMethod("getLoggerList").invoke(iLoggerFactory);
            for (Object logger : loggers) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("name", logger.getClass().getMethod("getName").invoke(logger));
                Object level = logger.getClass().getMethod("getLevel").invoke(logger);
                item.put("level", level == null ? "null" : level.toString());
                result.add(item);
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> detectLog4j2() {
        List<Map<String, Object>> result = new ArrayList<>();
        try {
            Class<?> logManagerClass = Class.forName("org.apache.logging.log4j.LogManager");
            Object context = logManagerClass.getMethod("getContext", boolean.class).invoke(null, false);
            Map<String, Object> loggers = (Map<String, Object>) context.getClass()
                    .getMethod("getLoggers").invoke(context);
            for (Object logger : loggers.values()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("name", logger.getClass().getMethod("getName").invoke(logger));
                Object level = logger.getClass().getMethod("getLevel").invoke(logger);
                item.put("level", level == null ? "null" : level.toString());
                result.add(item);
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    public Map<String, Object> setLevel(String loggerName, String level) {
        if (Compat.isBlank(loggerName)) {
            throw new IllegalArgumentException("loggerName is required");
        }
        if (Compat.isBlank(level)) {
            throw new IllegalArgumentException("level is required");
        }
        if (setLogbackLevel(loggerName, level)) {
            return Maps.of("logger", loggerName, "level", level, "framework", "logback", "status", "ok");
        }
        if (setLog4j2Level(loggerName, level)) {
            return Maps.of("logger", loggerName, "level", level, "framework", "log4j2", "status", "ok");
        }
        throw new IllegalStateException("No supported logging framework found");
    }

    private boolean setLogbackLevel(String loggerName, String level) {
        try {
            Class<?> factoryClass = Class.forName("org.slf4j.LoggerFactory");
            Object iLoggerFactory = factoryClass.getMethod("getILoggerFactory").invoke(null);
            Class<?> loggerClass = Class.forName("ch.qos.logback.classic.Logger");
            Class<?> levelClass = Class.forName("ch.qos.logback.classic.Level");
            if (!Class.forName("ch.qos.logback.classic.LoggerContext").isInstance(iLoggerFactory)) {
                return false;
            }
            Object logger = iLoggerFactory.getClass().getMethod("getLogger", String.class).invoke(iLoggerFactory, loggerName);
            Object levelObj = levelClass.getField(level.toUpperCase()).get(null);
            loggerClass.getMethod("setLevel", levelClass).invoke(logger, levelObj);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean setLog4j2Level(String loggerName, String level) {
        try {
            Class<?> logManagerClass = Class.forName("org.apache.logging.log4j.LogManager");
            Object context = logManagerClass.getMethod("getContext", boolean.class).invoke(null, false);
            Object logger = context.getClass().getMethod("getLogger", String.class).invoke(context, loggerName);
            Class<?> levelClass = Class.forName("org.apache.logging.log4j.Level");
            Object levelObj = levelClass.getField(level.toUpperCase()).get(null);
            logger.getClass().getMethod("setLevel", levelClass).invoke(logger, levelObj);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }
}
