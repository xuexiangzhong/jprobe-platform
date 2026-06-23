package com.jprobe.core.classkit;

import com.jprobe.core.util.Compat;

import java.io.IOException;
import java.io.InputStream;
import java.lang.instrument.Instrumentation;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 导出类字节码（对标 Arthas dump / sc -d）。
 */
public class ClassDumpService {

    public Map<String, Object> dumpClass(Instrumentation instrumentation, String className) throws IOException {
        if (Compat.isBlank(className)) {
            throw new IllegalArgumentException("className is required");
        }
        Class<?> clazz = findClass(instrumentation, className.trim());
        if (clazz == null) {
            throw new IllegalArgumentException("Class not found: " + className);
        }

        byte[] bytes = readClassBytes(clazz);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("className", clazz.getName());
        result.put("classLoader", clazz.getClassLoader() == null
                ? "BootstrapClassLoader" : clazz.getClassLoader().getClass().getName());
        result.put("sizeBytes", bytes.length);
        result.put("contentBase64", Base64.getEncoder().encodeToString(bytes));
        return result;
    }

    private Class<?> findClass(Instrumentation instrumentation, String className) {
        for (Class<?> clazz : instrumentation.getAllLoadedClasses()) {
            if (clazz != null && className.equals(clazz.getName())) {
                return clazz;
            }
        }
        return null;
    }

    private byte[] readClassBytes(Class<?> clazz) throws IOException {
        String resource = clazz.getName().replace('.', '/') + ".class";
        ClassLoader loader = clazz.getClassLoader();
        InputStream input = loader == null
                ? ClassLoader.getSystemResourceAsStream(resource)
                : loader.getResourceAsStream(resource);
        if (input == null) {
            throw new IOException("Unable to read class bytes for " + clazz.getName());
        }
        try (InputStream in = input) {
            return Compat.readAllBytes(in);
        }
    }
}
