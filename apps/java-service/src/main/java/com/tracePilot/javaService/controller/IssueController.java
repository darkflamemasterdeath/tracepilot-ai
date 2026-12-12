package com.tracePilot.javaService.controller;

import com.tracePilot.javaService.service.AiServiceClient;
import com.tracePilot.javaService.service.IssueQueryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/issues")
public class IssueController {

    @Autowired
    StringRedisTemplate redisTemplate;
    @Autowired
    AiServiceClient aiServiceClient;

    @Autowired
    IssueQueryService issueQueryService;

    @GetMapping
    public IssueQueryService.PageResult list(
            @RequestParam String appKey,
            @RequestParam(required = false) Long start,
            @RequestParam(required = false) Long end,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        // start/end 为 epoch 毫秒，按 lastSeenAt 过滤；不传则不限
        return issueQueryService.list(appKey, start, end, page, pageSize);
    }

    @GetMapping("/{id}")
    public ResponseEntity<IssueQueryService.Detail> detail(
            @PathVariable long id,
            @RequestParam String appKey
    ) {
        IssueQueryService.Detail detail = issueQueryService.detail(appKey, id);
        if (detail == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(detail);
    }

    @PostMapping("/{id}/resolve")
    public ResponseEntity<Void> resolve(
            @PathVariable long id,
            @RequestParam String appKey,
            @RequestParam(required = false) String note,
            @RequestBody(required = false) Map<String, String> body
    ) {
        String resolvedNote = note;
        if (resolvedNote == null && body != null) {
            resolvedNote = body.getOrDefault("resolutionNote", body.get("note"));
        }
        if (!issueQueryService.resolve(appKey, id, resolvedNote)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok().build();
    }
    /** 诊断历史（含当前/历次结果），刷新页面后回看用 */
    @GetMapping(value = "/{id}/diagnoses", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<String> diagnoses(@PathVariable long id, @RequestParam String appKey) {
        return aiServiceClient.diagnoses(id);
    }

    @PostMapping(value = "/{id}/diagnose", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> diagnose(
            @PathVariable long id,
            @RequestParam String appKey
    ){
        Long eventId = issueQueryService.diagnoseEventId(appKey, id);
        if (eventId == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Issue or event not found");
        }
        // 防重复触发：同一 Issue 同时只许一次诊断。SETNX 语义的原子上锁，锁随流结束（完成/出错/客户端断开）释放
        String lockKey = "diagnose:" + id;
        Boolean locked = redisTemplate.opsForValue().setIfAbsent(lockKey, "1", Duration.ofMinutes(10));
        if (!Boolean.TRUE.equals(locked)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Diagnosis already running");
        }
        return aiServiceClient.diagnoseStream(eventId)
                .doFinally(sig -> redisTemplate.delete(lockKey));
    }
}
