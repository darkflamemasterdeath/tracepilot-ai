package com.tracePilot.javaService.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.google.debugging.sourcemap.SourceMapConsumerV3;
import com.google.debugging.sourcemap.proto.Mapping.OriginalMapping;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.*;

@Service
public class SourceMapResolver {

    private static final int CONTEXT_RADIUS = 15;

    private final StackFrameParser stackFrameParser = new StackFrameParser();

    private final Cache<String, ParsedSourceMap> mapCache = Caffeine.newBuilder()
            .maximumSize(64)
            .expireAfterAccess(Duration.ofMinutes(30))
            .build();

    private record ParsedSourceMap(SourceMapConsumerV3 consumer, Map<String, String[]> sourcesLines) {
    }

    public record Resolved(String fileName, int line, int column) {
    }

    public record Snippet(int startLine, String code) {
    }

    public record Restored(String fileName, int line, int column, int startLine, String snippet) {
    }

    public Resolved resolve(String mapJson, int line, int column) {
        ParsedSourceMap parsed = getOrParseRaw(mapJson);
        return resolveParsed(parsed, line, column);
    }

    public String snippet(String mapJson, String fileName, int line) {
        ParsedSourceMap parsed = getOrParseRaw(mapJson);
        Snippet result = extractSnippet(parsed, fileName, line);
        return result == null ? null : result.code();
    }

    public Restored restore(String stackLine, String mapJson) {
        StackFrameParser.Frame frame = stackFrameParser.parse(stackLine);
        if (frame == null) {
            return null;
        }
        ParsedSourceMap parsed = getOrParseRaw(mapJson);
        return restoreFromParsed(parsed, frame.line(), frame.column());
    }

    public List<Restored> restoreAll(String rawStack, String mapJson) {
        List<Restored> list = new ArrayList<>();
        List<StackFrameParser.Frame> frames = stackFrameParser.parseAll(rawStack);
        if (frames.isEmpty()) {
            return list;
        }
        ParsedSourceMap parsed = getOrParseRaw(mapJson);
        if (parsed == null) {
            return list;
        }
        for (StackFrameParser.Frame frame : frames) {
            Restored restored = restoreFromParsed(parsed, frame.line(), frame.column());
            if (restored != null) {
                list.add(restored);
            }
        }
        return list;
    }

    public List<Restored> restoreStored(String rawStack, Path directory) throws IOException {
        List<Restored> list = new ArrayList<>();
        List<StackFrameParser.Frame> frames = stackFrameParser.parseAll(rawStack);
        if (frames.isEmpty()) {
            return List.of();
        }
        Map<String, ParsedSourceMap> localLookups = new HashMap<>();
        for (StackFrameParser.Frame frame : frames) {
            ParsedSourceMap parsed;
            if (localLookups.containsKey(frame.fileName())) {
                parsed = localLookups.get(frame.fileName());
            } else {
                parsed = loadAndCacheFile(directory.resolve(frame.fileName() + ".map"));
                localLookups.put(frame.fileName(), parsed);
            }
            if (parsed == null) {
                continue;
            }
            Restored restored = restoreFromParsed(parsed, frame.line(), frame.column());
            if (restored != null) {
                list.add(restored);
            }
        }
        return list;
    }

    long cacheSize() {
        return mapCache.estimatedSize();
    }

    private ParsedSourceMap loadAndCacheFile(Path mapFile) throws IOException {
        if (!Files.exists(mapFile)) {
            return null;
        }
        FileTime mtime = Files.getLastModifiedTime(mapFile);
        String key = mapFile.toAbsolutePath().normalize() + "@" + mtime.toMillis();
        ParsedSourceMap cached = mapCache.getIfPresent(key);
        if (cached != null) {
            return cached;
        }
        String mapJson = Files.readString(mapFile, StandardCharsets.UTF_8);
        ParsedSourceMap parsed = parseSourceMap(mapJson);
        if (parsed != null) {
            mapCache.put(key, parsed);
        }
        return parsed;
    }

    private ParsedSourceMap getOrParseRaw(String mapJson) {
        if (mapJson == null || mapJson.isBlank()) {
            return null;
        }
        String key = "raw:" + sha256Hex(mapJson);
        ParsedSourceMap cached = mapCache.getIfPresent(key);
        if (cached != null) {
            return cached;
        }
        ParsedSourceMap parsed = parseSourceMap(mapJson);
        if (parsed != null) {
            mapCache.put(key, parsed);
        }
        return parsed;
    }

    private ParsedSourceMap parseSourceMap(String mapJson) {
        if (mapJson == null) {
            return null;
        }
        SourceMapConsumerV3 consumer = new SourceMapConsumerV3();
        try {
            consumer.parse(mapJson);
        } catch (Exception e) {
            return null;
        }
        Map<String, String[]> sourcesLines = new HashMap<>();
        if (consumer.getOriginalSources() != null && consumer.getOriginalSourcesContent() != null) {
            List<String> files = new ArrayList<>(consumer.getOriginalSources());
            List<String> bodies = new ArrayList<>(consumer.getOriginalSourcesContent());
            int count = Math.min(files.size(), bodies.size());
            for (int i = 0; i < count; i++) {
                String body = bodies.get(i);
                if (body != null) {
                    sourcesLines.put(files.get(i), body.split("\n", -1));
                }
            }
        }
        return new ParsedSourceMap(consumer, sourcesLines);
    }

    private Resolved resolveParsed(ParsedSourceMap parsed, int line, int column) {
        if (parsed == null) {
            return null;
        }
        OriginalMapping mapping = parsed.consumer().getMappingForLine(line, column);
        if (mapping == null) {
            return null;
        }
        return new Resolved(
                mapping.getOriginalFile(),
                mapping.getLineNumber(),
                mapping.getColumnPosition()
        );
    }

    private Snippet extractSnippet(ParsedSourceMap parsed, String fileName, int line) {
        if (parsed == null || fileName == null) {
            return null;
        }
        String[] lines = parsed.sourcesLines().get(fileName);
        if (lines == null) {
            return null;
        }
        int center = Math.max(0, line - 1);
        int from = Math.max(0, center - CONTEXT_RADIUS);
        int to = Math.min(lines.length, center + CONTEXT_RADIUS + 1);
        return new Snippet(from + 1, String.join("\n", Arrays.copyOfRange(lines, from, to)));
    }

    private Restored restoreFromParsed(ParsedSourceMap parsed, int line, int column) {
        Resolved resolved = resolveParsed(parsed, line, column);
        if (resolved == null) {
            return null;
        }
        // 还原后的文件名才暴露框架内部帧（打包场景原始堆栈只有 bundle 名，StackFrameParser 的
        // node_modules 过滤够不着）——沿用同一约定：node_modules 一律当噪音丢弃
        if (resolved.fileName().contains("node_modules")) {
            return null;
        }
        Snippet snippet = extractSnippet(parsed, resolved.fileName(), resolved.line());
        return new Restored(
                resolved.fileName(),
                resolved.line(),
                resolved.column(),
                snippet == null ? 0 : snippet.startLine(),
                snippet == null ? null : snippet.code()
        );
    }

    private static String sha256Hex(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
