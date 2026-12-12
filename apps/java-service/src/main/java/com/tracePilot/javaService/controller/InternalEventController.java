package com.tracePilot.javaService.controller;

import com.tracePilot.javaService.service.IssueQueryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@RestController
@RequestMapping("/internal/v1/events")
public class InternalEventController {

    @Autowired
    IssueQueryService issueQueryService;

    @Value("${tracepilot.internal-token}")
    String internalToken;

    @GetMapping("/{eventId}/context")
    public ResponseEntity<IssueQueryService.Context> context(
            @PathVariable long eventId,
            @RequestHeader(value = "X-Internal-Token", required = false) String token
    ) {
        if (!isAuthorized(token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        IssueQueryService.Context context = issueQueryService.context(eventId);
        if (context == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(context);
    }

    private boolean isAuthorized(String token) {
        if (token == null || internalToken == null || internalToken.isBlank()) {
            return false;
        }
        return MessageDigest.isEqual(
                token.getBytes(StandardCharsets.UTF_8),
                internalToken.getBytes(StandardCharsets.UTF_8)
        );
    }
}
