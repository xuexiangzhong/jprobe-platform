package com.jprobe.core.dump;

import com.jprobe.core.util.Maps;
import com.sun.management.HotSpotDiagnosticMXBean;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Heap Dump（HotSpotDiagnosticMXBean，对标 Arthas heapdump）。
 */
public class HeapDumpService {

    private static final HeapDumpService INSTANCE = new HeapDumpService();

    public static HeapDumpService getInstance() {
        return INSTANCE;
    }

    private static final long MAX_INLINE_DOWNLOAD_BYTES = 32L * 1024 * 1024;
    private static final ConcurrentHashMap<String, DumpRecord> DUMPS = new ConcurrentHashMap<>();

    public Map<String, Object> createDump(boolean live) throws IOException {
        Path dir = Paths.get(System.getProperty("java.io.tmpdir"), "jprobe", "dumps");
        Files.createDirectories(dir);
        String dumpId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        Path file = dir.resolve("heap-" + dumpId + ".hprof");

        HotSpotDiagnosticMXBean diagnostic = ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class);
        diagnostic.dumpHeap(file.toAbsolutePath().toString(), live);

        long size = Files.size(file);
        DumpRecord record = new DumpRecord(dumpId, file, size, System.currentTimeMillis());
        DUMPS.put(dumpId, record);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("dumpId", dumpId);
        result.put("fileName", file.getFileName().toString());
        result.put("path", file.toAbsolutePath().toString());
        result.put("sizeBytes", size);
        result.put("live", live);
        result.put("downloadable", true);
        result.put("inlineDownloadMaxBytes", MAX_INLINE_DOWNLOAD_BYTES);
        result.put("createdAt", String.valueOf(record.createdAt()));
        return result;
    }

    public Map<String, Object> downloadDump(String dumpId) throws IOException {
        DumpRecord record = DUMPS.get(dumpId);
        if (record == null) {
            throw new IllegalArgumentException("Heap dump not found: " + dumpId);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("dumpId", dumpId);
        result.put("fileName", record.path().getFileName().toString());
        result.put("sizeBytes", record.sizeBytes());
        result.put("path", record.path().toAbsolutePath().toString());

        if (record.sizeBytes() > MAX_INLINE_DOWNLOAD_BYTES) {
            result.put("supported", false);
            result.put("message", "File exceeds inline limit; use stream download API");
            return result;
        }

        byte[] content = Files.readAllBytes(record.path());
        result.put("supported", true);
        result.put("contentBase64", Base64.getEncoder().encodeToString(content));
        return result;
    }

    public Map<String, Object> readChunk(String dumpId, long offset, int length) throws IOException {
        DumpRecord record = DUMPS.get(dumpId);
        if (record == null) {
            throw new IllegalArgumentException("Heap dump not found: " + dumpId);
        }
        int chunkSize = Math.min(Math.max(length, 1), 1024 * 1024);
        long safeOffset = Math.max(offset, 0);

        try (FileChannel channel = FileChannel.open(record.path(), StandardOpenOption.READ)) {
            long totalSize = channel.size();
            if (safeOffset >= totalSize) {
                return Maps.of(
                        "dumpId", dumpId,
                        "offset", safeOffset,
                        "length", 0,
                        "totalSize", totalSize,
                        "eof", true,
                        "contentBase64", ""
                );
            }
            int toRead = (int) Math.min(chunkSize, totalSize - safeOffset);
            java.nio.ByteBuffer buffer = java.nio.ByteBuffer.allocate(toRead);
            channel.position(safeOffset);
            int read = channel.read(buffer);
            byte[] bytes = buffer.array();
            if (read < toRead) {
                bytes = Arrays.copyOf(bytes, Math.max(read, 0));
            }
            long nextOffset = safeOffset + Math.max(read, 0);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("dumpId", dumpId);
            result.put("fileName", record.path().getFileName().toString());
            result.put("offset", safeOffset);
            result.put("length", Math.max(read, 0));
            result.put("totalSize", totalSize);
            result.put("eof", nextOffset >= totalSize);
            result.put("contentBase64", Base64.getEncoder().encodeToString(bytes));
            return result;
        }
    }

    public Map<String, Object> listDumps() {
        List<Map<String, Object>> dumps = new ArrayList<>();
        for (DumpRecord record : DUMPS.values()) {
            dumps.add(record.toMap());
        }
        return Maps.of(
                "dumps", dumps,
                "count", DUMPS.size()
        );
    }

    private static final class DumpRecord {
        private final String dumpId;
        private final Path path;
        private final long sizeBytes;
        private final long createdAt;

        private DumpRecord(String dumpId, Path path, long sizeBytes, long createdAt) {
            this.dumpId = dumpId;
            this.path = path;
            this.sizeBytes = sizeBytes;
            this.createdAt = createdAt;
        }

        Path path() {
            return path;
        }

        long sizeBytes() {
            return sizeBytes;
        }

        long createdAt() {
            return createdAt;
        }

        Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("dumpId", dumpId);
            map.put("fileName", path.getFileName().toString());
            map.put("sizeBytes", sizeBytes);
            map.put("path", path.toAbsolutePath().toString());
            map.put("createdAt", String.valueOf(createdAt));
            map.put("downloadable", true);
            return map;
        }
    }
}
