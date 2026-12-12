package com.tracePilot.javaService.controller;

import com.tracePilot.javaService.service.IngestService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/ingest")
public class IngestController {
    @Autowired
    IngestService ingestService;

    @PostMapping("/batch")
    public ResponseEntity<Map<String, Boolean>> batch(
            @RequestHeader(value = "X-App-Key", required = false) String headerKey,
            @RequestParam(value = "appKey", required = false) String appKey,
            @RequestBody Map<String, Object> body
    ) {
        String key = (headerKey != null && !headerKey.isBlank()) ? headerKey : appKey;
        if (key == null || key.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("accepted", false));
        }
        ingestService.batch(body, key);
        return ResponseEntity.accepted().body(Map.of("accepted", true));
    }
}
