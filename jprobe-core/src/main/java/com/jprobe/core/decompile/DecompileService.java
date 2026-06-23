package com.jprobe.core.decompile;

import com.jprobe.core.util.Compat;
import com.jprobe.core.util.Maps;
import org.benf.cfr.reader.api.CfrDriver;
import org.benf.cfr.reader.api.OutputSinkFactory;
import org.benf.cfr.reader.api.OutputSinkFactory.SinkClass;
import org.benf.cfr.reader.api.OutputSinkFactory.SinkType;

import java.io.InputStream;
import java.lang.instrument.Instrumentation;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * CFR 反编译封装（对标 Arthas jad）。
 */
public class DecompileService {

    public Map<String, Object> decompile(Instrumentation instrumentation, String className) throws Exception {
        byte[] bytecode = loadBytecode(instrumentation, className);
        String source = decompileBytecode(bytecode);
        return Maps.of(
                "className", className,
                "source", source,
                "lines", source.isEmpty() ? 0 : source.split("\n", -1).length
        );
    }

    private byte[] loadBytecode(Instrumentation instrumentation, String className) throws Exception {
        Class<?> clazz = null;
        for (Class<?> loaded : instrumentation.getAllLoadedClasses()) {
            if (loaded != null && className.equals(loaded.getName())) {
                clazz = loaded;
                break;
            }
        }
        if (clazz == null) {
            throw new ClassNotFoundException(className);
        }

        String resource = className.replace('.', '/') + ".class";
        ClassLoader loader = clazz.getClassLoader();
        try (InputStream input = loader == null
                ? ClassLoader.getSystemResourceAsStream(resource)
                : loader.getResourceAsStream(resource)) {
            if (input == null) {
                throw new IllegalStateException("Unable to load bytecode for " + className);
            }
            return Compat.readAllBytes(input);
        }
    }

    private String decompileBytecode(byte[] bytecode) throws Exception {
        Path temp = Files.createTempFile("jprobe-decompile-", ".class");
        try {
            Files.write(temp, bytecode);
            AtomicReference<StringBuilder> buffer = new AtomicReference<>(new StringBuilder());
            OutputSinkFactory sinkFactory = new OutputSinkFactory() {
                @Override
                public List<SinkClass> getSupportedSinks(SinkType sinkType, Collection<SinkClass> available) {
                    return Collections.singletonList(SinkClass.STRING);
                }

                @Override
                @SuppressWarnings("unchecked")
                public <T> Sink<T> getSink(SinkType sinkType, SinkClass sinkClass) {
                    return value -> buffer.get().append(value);
                }
            };

            Map<String, String> options = new HashMap<>();
            options.put("showversion", "false");

            CfrDriver driver = new CfrDriver.Builder()
                    .withOptions(options)
                    .withOutputSink(sinkFactory)
                    .build();
            driver.analyse(Collections.singletonList(temp.toAbsolutePath().toString()));
            return buffer.get().toString();
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
