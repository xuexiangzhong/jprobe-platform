package com.jprobe.core.classkit;

import java.lang.instrument.Instrumentation;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 类方法列表（对标 Arthas sm）。
 */
public class ClassMethodService {

    public List<Map<String, Object>> listMethods(Instrumentation instrumentation, String className) throws ClassNotFoundException {
        Class<?> clazz = resolveClass(instrumentation, className);
        List<Map<String, Object>> methods = new ArrayList<>();
        for (Method method : clazz.getDeclaredMethods()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", method.getName());
            item.put("returnType", method.getReturnType().getName());
            item.put("parameterTypes", parameterTypes(method));
            item.put("modifiers", Modifier.toString(method.getModifiers()));
            methods.add(item);
        }
        return methods;
    }

    private Class<?> resolveClass(Instrumentation instrumentation, String className) throws ClassNotFoundException {
        for (Class<?> clazz : instrumentation.getAllLoadedClasses()) {
            if (clazz != null && className.equals(clazz.getName())) {
                return clazz;
            }
        }
        throw new ClassNotFoundException(className);
    }

    private List<String> parameterTypes(Method method) {
        List<String> types = new ArrayList<>();
        for (Class<?> type : method.getParameterTypes()) {
            types.add(type.getName());
        }
        return types;
    }
}
