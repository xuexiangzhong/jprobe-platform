package com.jprobe.core.classkit;

import com.jprobe.core.util.Maps;

import java.lang.instrument.Instrumentation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ClassLoader 列表与层级关系。
 */
public class ClassLoaderService {

    public List<Map<String, Object>> listClassLoaders(Instrumentation instrumentation) {
        Map<ClassLoader, Map<String, Object>> loaders = new IdentityHashMap<>();
        loaders.put(null, loaderInfo(null));
        for (Class<?> clazz : instrumentation.getAllLoadedClasses()) {
            if (clazz != null) {
                loaders.putIfAbsent(clazz.getClassLoader(), loaderInfo(clazz.getClassLoader()));
            }
        }
        return new ArrayList<>(loaders.values());
    }

    public List<Map<String, Object>> buildTree(Instrumentation instrumentation) {
        List<Map<String, Object>> flat = listClassLoaders(instrumentation);
        return Collections.singletonList(Maps.of("nodes", flat, "count", flat.size()));
    }

    private Map<String, Object> loaderInfo(ClassLoader loader) {
        Map<String, Object> info = new LinkedHashMap<>();
        if (loader == null) {
            info.put("name", "bootstrap");
            info.put("parent", null);
            return info;
        }
        ClassLoader parent = loader.getParent();
        info.put("name", loader.getClass().getName());
        info.put("hash", Integer.toHexString(System.identityHashCode(loader)));
        info.put("parent", parent == null ? "bootstrap" : parent.getClass().getName());
        return info;
    }
}
