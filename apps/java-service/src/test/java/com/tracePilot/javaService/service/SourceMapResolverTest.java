package com.tracePilot.javaService.service;


import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

public class SourceMapResolverTest {


    @Test
    void resolveReadsOriginalPositionFromMap(){
        String mapJson = """
        {
          "version": 3,
          "file": "index.js",
          "sources": ["App.tsx"],
          "sourcesContent": ["L1\\nL2\\nL3\\nL4\\nL5\\nL6\\nL7\\nL8\\nL9\\nL10\\nL11\\nL12\\nL13\\nL14\\nL15\\nL16\\nL17\\nL18\\nL19\\nL20"],
          "mappings": "AAAA"
        }
        """;
        String snippet = new SourceMapResolver().snippet(mapJson, "App.tsx", 1);
        System.out.println(snippet);
        assertEquals(
                "L5\nL6\nL7\nL8\nL9\nL10\nL11\nL12\nL13\nL14\nL15\nL16\nL17\nL18\nL19\nL20",
                new SourceMapResolver().snippet(mapJson, "App.tsx", 20)
        );
    }
}
