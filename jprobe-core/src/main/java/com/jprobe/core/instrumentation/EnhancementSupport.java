package com.jprobe.core.instrumentation;

import com.jprobe.core.util.PatternMatcher;
import net.bytebuddy.agent.builder.AgentBuilder;
import net.bytebuddy.agent.builder.ResettableClassFileTransformer;
import net.bytebuddy.asm.Advice;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.matcher.ElementMatcher;
import net.bytebuddy.matcher.ElementMatchers;

import java.lang.instrument.Instrumentation;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * 按类名模式精确安装 ByteBuddy Advice，避免全量 retransform。
 */
public final class EnhancementSupport {

    private EnhancementSupport() {
    }

    public static Set<Class<?>> findLoadedClasses(Instrumentation instrumentation, String classPattern) {
        Set<Class<?>> matched = new HashSet<>();
        for (Class<?> clazz : instrumentation.getAllLoadedClasses()) {
            if (clazz != null && PatternMatcher.matches(clazz.getName(), classPattern)) {
                matched.add(clazz);
            }
        }
        return matched;
    }

    public static ResettableClassFileTransformer installAdvice(
            Instrumentation instrumentation,
            Collection<String> classPatterns,
            Class<?> adviceClass,
            ElementMatcher.Junction<? super MethodDescription> methodMatcher) {

        ElementMatcher.Junction<TypeDescription> typeMatcher = ElementMatchers.none();
        for (String pattern : classPatterns) {
            typeMatcher = typeMatcher.or(ElementMatchers.nameMatches(PatternMatcher.toRegex(pattern)));
        }
        if (classPatterns.isEmpty()) {
            typeMatcher = ElementMatchers.none();
        }

        return new AgentBuilder.Default()
                .with(AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)
                .with(AgentBuilder.TypeStrategy.Default.REDEFINE)
                .ignore(ElementMatchers.nameStartsWith("java.")
                        .or(ElementMatchers.nameStartsWith("javax."))
                        .or(ElementMatchers.nameStartsWith("sun."))
                        .or(ElementMatchers.nameStartsWith("jdk."))
                        .or(ElementMatchers.nameStartsWith("com.jprobe.")))
                .type(typeMatcher)
                .transform((builder, typeDescription, classLoader, module, protectionDomain) ->
                        builder.visit(Advice.to(adviceClass).on(methodMatcher)))
                .installOn(instrumentation);
    }

    public static void retransform(Instrumentation instrumentation, Collection<Class<?>> classes) {
        if (classes.isEmpty()) {
            return;
        }
        try {
            instrumentation.retransformClasses(classes.toArray(new Class<?>[0]));
        } catch (Exception ignored) {
            for (Class<?> clazz : classes) {
                try {
                    instrumentation.retransformClasses(clazz);
                } catch (Exception ignoredSingle) {
                }
            }
        }
    }

    public static void reset(Instrumentation instrumentation, ResettableClassFileTransformer transformer) {
        if (transformer != null) {
            transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION);
        }
    }
}
