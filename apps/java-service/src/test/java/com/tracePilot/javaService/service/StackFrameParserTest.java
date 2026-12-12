package com.tracePilot.javaService.service;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StackFrameParserTest {

    private static final String MAP_JSON = """
            {
              "version": 3,
              "file": "index.js",
              "sources": ["App.tsx"],
              "sourcesContent": ["L1\\nL2\\nL3\\nL4\\nL5\\nL6\\nL7\\nL8\\nL9\\nL10\\nL11\\nL12\\nL13\\nL14\\nL15\\nL16\\nL17\\nL18\\nL19\\nL20"],
              "mappings": "AAAA"
            }
            """;

    private static final String SNIPPET = """
            L1
            L2
            L3
            L4
            L5
            L6
            L7
            L8
            L9
            L10
            L11
            L12
            L13
            L14
            L15
            L16""";

    @Test
    void restoreOneGeneratedLine() {
        SourceMapResolver.Restored restored = new SourceMapResolver().restore(
                "at onClick (http://localhost:4173/assets/index.js:1:1)",
                MAP_JSON
        );
        assertEquals("App.tsx", restored.fileName());
        assertEquals(1, restored.line());
        assertEquals(1, restored.column());
        assertEquals(1, restored.startLine());
        assertEquals(SNIPPET, restored.snippet());
    }

    @Test
    void restoreAllKeepsOnlyMappedFrame() {
        String raw = """
                TypeError: Cannot read properties of null (reading 'items')
                    at onClick (http://localhost:4173/assets/index.js:1:1)
                    at executeDispatch (http://localhost:4173/node_modules/react-dom.js:100:5)
                    at other (http://localhost:4173/assets/index.js:9:1)
                """;
        List<SourceMapResolver.Restored> list = new SourceMapResolver().restoreAll(raw, MAP_JSON);
        assertEquals(1, list.size());
        assertEquals("App.tsx", list.get(0).fileName());
        assertEquals(1, list.get(0).line());
        assertEquals(1, list.get(0).column());
        assertEquals(1, list.get(0).startLine());
        assertEquals(SNIPPET, list.get(0).snippet());
    }


    @Test
    void restoreStoredReadsEachGeneratedFileAndReusesCache() throws IOException {
        Path dir = Files.createTempDirectory("sourcemaps");
        Files.writeString(dir.resolve("index.js.map"), MAP_JSON);
        Files.writeString(dir.resolve("OrderModal.js.map"), """
            {
              "version": 3,
              "file": "OrderModal.js",
              "sources": ["OrderModal.tsx"],
              "sourcesContent": ["M1\\nM2"],
              "mappings": "AAAA"
            }
            """);
        String raw = """
            TypeError: Cannot read properties of null (reading 'items')
                at onClick (http://localhost:4173/assets/index.js:1:1)
                at render (http://localhost:4173/assets/OrderModal.js:1:1)
                at executeDispatch (http://localhost:4173/node_modules/react-dom.js:100:5)
                at missing (http://localhost:4173/assets/other.js:1:1)
            """;
        SourceMapResolver resolver = new SourceMapResolver();
        List<SourceMapResolver.Restored> list = resolver.restoreStored(raw, dir);
        assertEquals(2, list.size());
        assertEquals("App.tsx", list.get(0).fileName());
        assertEquals(1, list.get(0).startLine());
        assertEquals(SNIPPET, list.get(0).snippet());
        assertEquals("OrderModal.tsx", list.get(1).fileName());
        assertEquals(1, list.get(1).startLine());
        assertEquals("M1\nM2", list.get(1).snippet());
        assertEquals(2L, resolver.cacheSize());

        List<SourceMapResolver.Restored> cachedList = resolver.restoreStored(raw, dir);
        assertEquals(2, cachedList.size());
        assertEquals(2L, resolver.cacheSize());
    }

    @Test
    void normalizeMessageReplacesDynamicTokens() {
        assertEquals(
                "User <NUM> failed on order <UUID> hash <HEX>",
                IngestConsumerService.normalizeMessage(
                        "User 10024 failed on order 550e8400-e29b-41d4-a716-446655440000 hash 0xdeadbeef"
                )
        );
    }
}