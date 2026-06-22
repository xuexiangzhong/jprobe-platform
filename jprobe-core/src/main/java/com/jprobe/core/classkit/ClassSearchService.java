package com.jprobe.core.classkit;

import java.lang.instrument.Instrumentation;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 类搜索服务（对标 Arthas sc）。
 */
public class ClassSearchService {

    public List<Map<String, Object>> search(Instrumentation instrumentation, String pattern, int limit) {
        Class<?>[] loaded = instrumentation.getAllLoadedClasses();
        List<Map<String, Object>> results = new ArrayList<>();
        String normalized = pattern == null ? "" : pattern.trim();

        for (Class<?> clazz : loaded) {
            if (clazz == null || clazz.getName() == null) {
                continue;
            }
            if (!normalized.isEmpty() && !matches(clazz.getName(), normalized)) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", clazz.getName());
            item.put("classLoader", classLoaderName(clazz.getClassLoader()));
            item.put("interface", clazz.isInterface());
            item.put("annotation", clazz.isAnnotation());
            item.put("enum", clazz.isEnum());
            results.add(item);
            if (limit > 0 && results.size() >= limit) {
                break;
            }
        }
        return results;
    }

    private boolean matches(String className, String pattern) {
        if (pattern.contains("*")) {
            String regex = pattern.replace(".", "\\.").replace("*", ".*");
            return className.matches(regex);
        }
        return className.contains(pattern);
    }

    private String classLoaderName(ClassLoader loader) {
        if (loader == null) {
            return "bootstrap";
        }
        return loader.getClass().getName() + "@" + Integer.toHexString(System.identityHashCode(loader));
    }
}
