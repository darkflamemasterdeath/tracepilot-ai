package com.tracePilot.javaService.controller;

import com.tracePilot.javaService.service.SourceMapService;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.NoSuchAlgorithmException;

@RestController
@RequestMapping("/api/v1/sourcemaps")
public class SourceMapController {
    @Autowired
    SourceMapService sourceMapService;
    @PostMapping("/upload")
    public ResponseEntity<Void> upload(
            @RequestHeader("X-App-Key") String appKey,
            @RequestHeader("X-App-Secret") String appSecret,
            @RequestParam String release,
            @RequestParam String fileName,
            @RequestParam MultipartFile file
    ) throws NoSuchAlgorithmException, IOException {
        boolean accepted = sourceMapService.upload(appKey, appSecret, release, fileName, file);
        if (!accepted) {
            return ResponseEntity.status(401).build();
        }
        return ResponseEntity.ok().build();

    }
}
