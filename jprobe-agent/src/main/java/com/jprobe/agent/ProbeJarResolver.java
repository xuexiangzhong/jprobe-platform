package com.jprobe.agent;

import com.jprobe.core.util.Compat;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

/**
 * 解析 Attach 用的 Probe fat jar（必须是 jprobe-probe，绝不能是 jprobe-agent）。
 */
public final class ProbeJarResolver {

    private static final String PROBE_JAR_GLOB = "jprobe-probe-*.jar";
    private static final String EMBEDDED_PROBE_RESOURCE = "/META-INF/jprobe/embedded-probe.jar";
    private static final String PROBE_AGENT_CLASS = "com/jprobe/probe/ProbeAgent.class";
    private static final String EXPECTED_AGENT_CLASS = "com.jprobe.probe.ProbeAgent";
    private static final String HOST_MAIN_CLASS = "com.jprobe.agent.HostAgentMain";

    private static volatile Path cachedEmbeddedExtract;

    private ProbeJarResolver() {
    }

    static Path resolve(AgentStartupOptions options, Class<?> anchor) {
        if (options.getProbeJar() != null && Compat.isNotBlank(options.getProbeJar())) {
            Path configured = Paths.get(options.getProbeJar()).toAbsolutePath().normalize();
            validateProbeJar(configured);
            return configured;
        }

        Path embedded = resolveEmbeddedProbe(anchor);
        if (embedded != null) {
            validateProbeJar(embedded);
            return embedded;
        }

        Path location = codeSourceLocation(anchor);
        if (Files.isRegularFile(location)) {
            Path sibling = findProbeJarInDirectory(location.getParent());
            if (sibling != null) {
                validateProbeJar(sibling);
                return sibling;
            }
            throw probeJarNotFound(location.getParent());
        }

        if (Files.isDirectory(location)) {
            Path targetDir = location.getParent();
            Path packaged = findProbeJarInDirectory(targetDir);
            if (packaged != null) {
                validateProbeJar(packaged);
                return packaged;
            }
            if (targetDir != null) {
                Path moduleRoot = targetDir.getParent();
                if (moduleRoot != null) {
                    Path probeModuleTarget = moduleRoot.resolve("jprobe-probe").resolve("target");
                    packaged = findProbeJarInDirectory(probeModuleTarget);
                    if (packaged != null) {
                        validateProbeJar(packaged);
                        return packaged;
                    }
                }
            }
            throw probeJarNotFound(targetDir);
        }

        throw new IllegalStateException("Unable to locate probe jar from " + location);
    }

    private static Path resolveEmbeddedProbe(Class<?> anchor) {
        Path cached = cachedEmbeddedExtract;
        if (cached != null && Files.isRegularFile(cached)) {
            return cached;
        }
        synchronized (ProbeJarResolver.class) {
            cached = cachedEmbeddedExtract;
            if (cached != null && Files.isRegularFile(cached)) {
                return cached;
            }
            try (InputStream in = anchor.getResourceAsStream(EMBEDDED_PROBE_RESOURCE)) {
                if (in == null) {
                    return null;
                }
                Path extractDir = Paths.get(System.getProperty("java.io.tmpdir"), "jprobe");
                Files.createDirectories(extractDir);
                Path target = extractDir.resolve("embedded-probe.jar");
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
                cachedEmbeddedExtract = target.toAbsolutePath().normalize();
                return cachedEmbeddedExtract;
            } catch (IOException e) {
                throw new IllegalStateException("Failed to extract embedded probe jar", e);
            }
        }
    }

    private static IllegalStateException probeJarNotFound(Path dir) {
        return new IllegalStateException(
                "Probe jar (jprobe-probe) not found near " + dir
                        + ". Rebuild: mvn clean package -pl jprobe-probe,jprobe-agent -am"
                        + ". Do NOT use jprobe-agent.jar for attach — it is Host Agent only.");
    }

    private static Path codeSourceLocation(Class<?> anchor) {
        try {
            return Paths.get(anchor.getProtectionDomain().getCodeSource().getLocation().toURI())
                    .toAbsolutePath()
                    .normalize();
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Unable to locate probe jar", e);
        }
    }

    private static Path findProbeJarInDirectory(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            return null;
        }
        Path best = null;
        FileTime bestTime = null;
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, PROBE_JAR_GLOB)) {
            for (Path candidate : stream) {
                String name = candidate.getFileName().toString();
                if (name.startsWith("original-")) {
                    continue;
                }
                FileTime modified = Files.getLastModifiedTime(candidate);
                if (best == null || modified.compareTo(bestTime) > 0) {
                    best = candidate;
                    bestTime = modified;
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to scan probe jars in " + dir, e);
        }
        return best;
    }

    public static void validateProbeJar(Path jar) {
        if (!Files.isRegularFile(jar)) {
            throw new IllegalStateException("Probe jar not found: " + jar);
        }
        String name = jar.getFileName().toString();
        if (name.startsWith("jprobe-agent") && !name.contains("probe")) {
            throw new IllegalStateException(
                    "Wrong jar for attach: " + jar
                            + ". jprobe-agent.jar is Host Agent launcher only;"
                            + " use jprobe-probe.jar (or rebuild to embed probe in agent fat jar).");
        }
        try (JarFile jarFile = new JarFile(jar.toFile())) {
            Manifest manifest = jarFile.getManifest();
            if (manifest == null) {
                throw new IllegalStateException("Invalid probe jar (missing manifest): " + jar);
            }
            Attributes main = manifest.getMainAttributes();
            String agentClass = main.getValue("Agent-Class");
            String mainClass = main.getValue("Main-Class");
            if (HOST_MAIN_CLASS.equals(mainClass) && !EXPECTED_AGENT_CLASS.equals(agentClass)) {
                throw new IllegalStateException(
                        "Wrong jar for attach: " + jar + " is Host Agent (Main-Class="
                                + mainClass + "), not probe. Use jprobe-probe.jar.");
            }
            if (!EXPECTED_AGENT_CLASS.equals(agentClass)) {
                throw new IllegalStateException(
                        "Invalid probe jar (Agent-Class must be " + EXPECTED_AGENT_CLASS
                                + ", got " + agentClass + "): " + jar);
            }
            if (jarFile.getEntry(PROBE_AGENT_CLASS) == null) {
                throw new IllegalStateException("Invalid probe jar (missing ProbeAgent class): " + jar);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Unable to read probe jar: " + jar, e);
        }
    }
}
