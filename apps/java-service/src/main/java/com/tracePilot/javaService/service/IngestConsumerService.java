package com.tracePilot.javaService.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tracePilot.javaService.entity.ObsErrorEvent;
import com.tracePilot.javaService.entity.ObsIssue;
import com.tracePilot.javaService.entity.ObsPerfMetric;
import com.tracePilot.javaService.entity.ObsProject;
import com.tracePilot.javaService.mapper.ObsErrorEventMapper;
import com.tracePilot.javaService.mapper.ObsIssueMapper;
import com.tracePilot.javaService.mapper.ObsPerfMetricMapper;
import com.tracePilot.javaService.mapper.ObsProjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.data.redis.connection.stream.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Pattern;

@Slf4j
@Service
public class IngestConsumerService {

    private static final String STREAM_KEY = "stream:obs:ingest";
    private static final String GROUP_NAME = "cg-aggregator";
    private static final String CONSUMER_NAME = "java-1";
    private static final Duration UV_TTL = Duration.ofDays(30);

    private static final Pattern UUID_PATTERN = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"
    );
    private static final Pattern HEX_PATTERN = Pattern.compile("\\b0x[0-9a-fA-F]+\\b|\\b[0-9a-fA-F]{8,}\\b");
    private static final Pattern NUMBER_PATTERN = Pattern.compile("\\b\\d+(?:\\.\\d+)?\\b");
    private static final Pattern WHITESPACE_PATTERN = Pattern.compile("\\s+");

    @Autowired
    ObsPerfMetricMapper obsPerfMetricMapper;

    @Autowired
    ObsErrorEventMapper errorEventMapper;

    @Autowired
    ObsIssueMapper issueMapper;

    @Autowired
    ObsProjectMapper obsProjectMapper;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    StringRedisTemplate stringRedisTemplate;

    @Autowired
    SourceMapResolver sourceMapResolver;

    @Autowired
    StackFrameParser stackFrameParser;

    @PostConstruct
    public void ensureConsumerGroup() {
        try {
            if (Boolean.FALSE.equals(stringRedisTemplate.hasKey(STREAM_KEY))) {
                RecordId seedId = stringRedisTemplate.opsForStream()
                        .add(StreamRecords.string(java.util.Map.of("init", "1")).withStreamKey(STREAM_KEY));
                stringRedisTemplate.opsForStream().createGroup(STREAM_KEY, ReadOffset.from("0-0"), GROUP_NAME);
                if (seedId != null) {
                    stringRedisTemplate.opsForStream().delete(STREAM_KEY, seedId);
                }
            } else {
                stringRedisTemplate.opsForStream().createGroup(STREAM_KEY, ReadOffset.from("0-0"), GROUP_NAME);
            }
        } catch (RedisSystemException ex) {
            if (!isBusyGroup(ex)) {
                log.warn("Failed to ensure Redis consumer group {}: {}", GROUP_NAME, ex.getMessage());
            }
        }
    }

    @Scheduled(fixedDelay = 2000)
    public void consume() {
        List<MapRecord<String, Object, Object>> records;
        try {
            records = stringRedisTemplate.opsForStream().read(
                    Consumer.from(GROUP_NAME, CONSUMER_NAME),
                    StreamReadOptions.empty().count(20),
                    StreamOffset.create(STREAM_KEY, ReadOffset.lastConsumed())
            );
        } catch (RedisSystemException ex) {
            if (ex.getMessage() != null && ex.getMessage().contains("NOGROUP")) {
                ensureConsumerGroup();
            } else {
                log.warn("Failed to read from Redis stream {}: {}", STREAM_KEY, ex.getMessage());
            }
            return;
        }

        if (records == null || records.isEmpty()) {
            return;
        }

        for (MapRecord<String, Object, Object> record : records) {
            try {
                Object appKeyObj = record.getValue().get("appKey");
                Object payloadObj = record.getValue().get("payload");
                if (appKeyObj != null && payloadObj != null) {
                    saveErrors(String.valueOf(appKeyObj), String.valueOf(payloadObj));
                }
                stringRedisTemplate.opsForStream().acknowledge(STREAM_KEY, GROUP_NAME, record.getId());
            } catch (Exception ex) {
                log.error("Failed to process ingest record id={}: {}", record.getId(), ex.getMessage(), ex);
            }
        }
    }

    public void saveErrors(String appKey, String payload) throws NoSuchAlgorithmException {
        ObsProject project = obsProjectMapper.selectOne(
                new LambdaQueryWrapper<ObsProject>().eq(ObsProject::getAppKey, appKey)
        );
        if (project == null) {
            return;
        }

        JsonNode root = objectMapper.readTree(payload);
        JsonNode events = root.get("events");
        if (events == null || !events.isArray()) {
            return;
        }

        String release = root.path("release").asString(null);
        String sessionId = root.path("sessionId").asString("");
        String userId = root.path("userId").asString(null);
        String uvIdentifier = (userId != null && !userId.isBlank())
                ? userId
                : (sessionId.isBlank() ? null : sessionId);

        for (JsonNode event : events) {
            String category = event.path("category").asString("");
            if ("perf".equals(category)) {
                savePerfMetric(project.getId(), release, event);
                continue;
            }
            if (!"error".equals(category)) {
                continue;
            }
            saveErrorEvent(project.getId(), release, sessionId, uvIdentifier, event);
        }
    }

    private void savePerfMetric(Long projectId, String release, JsonNode event) {
        ObsPerfMetric metric = new ObsPerfMetric();
        metric.setProjectId(projectId);
        metric.setReleaseVersion(release);
        metric.setPageUrl(event.path("pageUrl").asString(""));
        if (event.hasNonNull("lcpMs")) {
            metric.setLcpMs(event.path("lcpMs").asDouble());
        }
        if (event.hasNonNull("inpMs")) {
            metric.setInpMs(event.path("inpMs").asDouble());
        }
        if (event.hasNonNull("clsScore")) {
            metric.setClsScore(event.path("clsScore").asDouble());
        }
        if (event.hasNonNull("fpsAvg")) {
            metric.setFpsAvg(event.path("fpsAvg").asDouble());
        }
        long recordedAt = event.path("occurredAt").asLong(System.currentTimeMillis());
        metric.setRecordedAt(OffsetDateTime.ofInstant(Instant.ofEpochMilli(recordedAt), ZoneOffset.UTC));
        obsPerfMetricMapper.insert(metric);
    }

    private void saveErrorEvent(Long projectId, String release, String sessionId, String uvIdentifier, JsonNode event)
            throws NoSuchAlgorithmException {
        String errorType = event.path("errorType").asString("error");
        String message = event.path("message").asString("");
        String rawStack = event.path("stack").asString(null);

        List<StackFrameParser.Frame> parsedFrames = stackFrameParser.parseAll(rawStack);
        String topFrameKey = parsedFrames.isEmpty()
                ? ""
                : parsedFrames.get(0).fileName() + ":" + parsedFrames.get(0).line();
        String fingerprintSource = projectId + "|" + errorType + "|" + topFrameKey + "|" + normalizeMessage(message);
        String fingerprint = sha256(fingerprintSource.getBytes(StandardCharsets.UTF_8));

        List<SourceMapResolver.Restored> resolvedFrames = List.of();
        String resolvedFramesJson = null;
        if (release != null && rawStack != null) {
            Path dir = Path.of("data", "sourcemaps", String.valueOf(projectId), release);
            try {
                resolvedFrames = sourceMapResolver.restoreStored(rawStack, dir);
            } catch (IOException e) {
                log.warn("Failed to restore source maps in {}: {}", dir, e.getMessage());
            }
        }

        // 监控 SDK 自身源码的帧是仪器噪音（workspace 包路径 packages/sdk/...，不走 node_modules 过滤）。
        // 业务帧进展示；整条全是 SDK 内部帧的判为 SDK 自错，不进 Issue（同 Sentry 的 SDK internal 过滤）
        List<SourceMapResolver.Restored> businessFrames = resolvedFrames.stream()
                .filter(frame -> !frame.fileName().contains("packages/sdk/"))
                .toList();
        if (!resolvedFrames.isEmpty() && businessFrames.isEmpty()) {
            log.info("Skip SDK-internal error: {} {}", errorType, message);
            return;
        }
        if (!businessFrames.isEmpty()) {
            // Jackson 3 的序列化异常是非受检的，无需 try/catch
            resolvedFramesJson = objectMapper.writeValueAsString(businessFrames);
        }

        String culprit = resolveCulprit(businessFrames, parsedFrames);

        ObsIssue issue = issueMapper.selectOne(
                new LambdaQueryWrapper<ObsIssue>()
                        .eq(ObsIssue::getProjectId, projectId)
                        .eq(ObsIssue::getFingerprint, fingerprint)
        );
        if (issue == null) {
            issue = new ObsIssue();
            issue.setProjectId(projectId);
            issue.setFingerprint(fingerprint);
            issue.setErrorType(errorType);
            issue.setErrorMessage(message);
            issue.setCulprit(culprit);
            issue.setOccurrenceCount(1L);
            issue.setAffectedUsers(1L);
            issue.setStatus("OPEN");
            issueMapper.insert(issue);
        } else {
            issue.setOccurrenceCount(issue.getOccurrenceCount() + 1);
            issue.setLastSeenAt(OffsetDateTime.now());
            if ((issue.getCulprit() == null || issue.getCulprit().isBlank()) && culprit != null) {
                issue.setCulprit(culprit);
            }
        }

        long affectedUsers = recordUniqueUser(issue.getId(), uvIdentifier, issue.getAffectedUsers());
        issue.setAffectedUsers(affectedUsers);
        issueMapper.updateById(issue);

        ObsErrorEvent row = new ObsErrorEvent();
        row.setIssueId(issue.getId());
        row.setProjectId(projectId);
        row.setReleaseVersion(release);
        row.setSessionId(sessionId);
        row.setUserIdentifier(uvIdentifier);
        row.setPageUrl(event.path("pageUrl").asString(""));
        row.setRawStack(rawStack);
        row.setResolvedFrames(resolvedFramesJson);
        row.setBreadcrumbs(event.path("breadcrumbs").toString());
        long occurredAt = event.path("occurredAt").asLong(System.currentTimeMillis());
        row.setOccurredAt(OffsetDateTime.ofInstant(Instant.ofEpochMilli(occurredAt), ZoneOffset.UTC));
        errorEventMapper.insert(row);
    }

    private long recordUniqueUser(Long issueId, String uvIdentifier, Long fallbackCount) {
        long fallback = fallbackCount == null ? 1L : fallbackCount;
        if (issueId == null || uvIdentifier == null || uvIdentifier.isBlank()) {
            return fallback;
        }
        try {
            String uvKey = "obs:uv:" + issueId;
            stringRedisTemplate.opsForHyperLogLog().add(uvKey, uvIdentifier);
            stringRedisTemplate.expire(uvKey, UV_TTL);
            Long size = stringRedisTemplate.opsForHyperLogLog().size(uvKey);
            return (size != null && size > 0) ? size : fallback;
        } catch (Exception ex) {
            log.warn("HyperLogLog update failed for issue {}: {}", issueId, ex.getMessage());
            return fallback;
        }
    }

    static String normalizeMessage(String message) {
        if (message == null || message.isBlank()) {
            return "";
        }
        String normalized = UUID_PATTERN.matcher(message).replaceAll("<UUID>");
        normalized = HEX_PATTERN.matcher(normalized).replaceAll("<HEX>");
        normalized = NUMBER_PATTERN.matcher(normalized).replaceAll("<NUM>");
        return WHITESPACE_PATTERN.matcher(normalized).replaceAll(" ").trim();
    }

    private static String resolveCulprit(
            List<SourceMapResolver.Restored> resolvedFrames,
            List<StackFrameParser.Frame> parsedFrames
    ) {
        if (resolvedFrames != null && !resolvedFrames.isEmpty()) {
            SourceMapResolver.Restored top = resolvedFrames.get(0);
            return top.fileName() + ":" + top.line();
        }
        if (parsedFrames != null && !parsedFrames.isEmpty()) {
            StackFrameParser.Frame top = parsedFrames.get(0);
            return top.fileName() + ":" + top.line();
        }
        return null;
    }

    private static boolean isBusyGroup(Throwable ex) {
        Throwable cur = ex;
        while (cur != null) {
            if (cur.getMessage() != null && cur.getMessage().contains("BUSYGROUP")) {
                return true;
            }
            cur = cur.getCause();
        }
        return false;
    }

    private static String sha256(byte[] bytes) throws NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }
}
