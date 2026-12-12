package com.tracePilot.javaService.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tracePilot.javaService.entity.ObsErrorEvent;
import com.tracePilot.javaService.entity.ObsIssue;
import com.tracePilot.javaService.entity.ObsProject;
import com.tracePilot.javaService.mapper.ObsErrorEventMapper;
import com.tracePilot.javaService.mapper.ObsIssueMapper;
import com.tracePilot.javaService.mapper.ObsPerfMetricMapper;
import com.tracePilot.javaService.mapper.ObsProjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Service
public class IssueQueryService {

    @Autowired
    ObsProjectMapper projectMapper;
    @Autowired
    ObsIssueMapper issueMapper;
    @Autowired
    ObsPerfMetricMapper perfMetricMapper;
    @Autowired
    ObsErrorEventMapper eventMapper;
    @Autowired
    AiServiceClient aiServiceClient;

    public PageResult list(String appKey, Long startMillis, Long endMillis, int page, int pageSize) {
        ObsProject project = projectMapper.selectOne(
                new LambdaQueryWrapper<ObsProject>().eq(ObsProject::getAppKey, appKey)
        );
        if (project == null) {
            return new PageResult(0, List.of());
        }

        // 分页参数收口：页码从 1 起、单页封顶 200，防手滑把库拖垮
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, pageSize), 200);
        OffsetDateTime start = startMillis == null
                ? null
                : OffsetDateTime.ofInstant(Instant.ofEpochMilli(startMillis), ZoneOffset.UTC);
        OffsetDateTime end = endMillis == null
                ? null
                : OffsetDateTime.ofInstant(Instant.ofEpochMilli(endMillis), ZoneOffset.UTC);

        LambdaQueryWrapper<ObsIssue> filter = new LambdaQueryWrapper<ObsIssue>()
                .eq(ObsIssue::getProjectId, project.getId())
                .ge(start != null, ObsIssue::getLastSeenAt, start)
                .le(end != null, ObsIssue::getLastSeenAt, end);

        Long total = issueMapper.selectCount(filter);
        List<ObsIssue> rows = issueMapper.selectList(filter
                .orderByDesc(ObsIssue::getLastSeenAt)
                .last("LIMIT " + safeSize + " OFFSET " + (safePage - 1) * safeSize));

        List<Item> items = rows.stream().map(row -> new Item(
                row.getId(),
                row.getErrorType(),
                row.getErrorMessage(),
                row.getCulprit(),
                row.getOccurrenceCount(),
                row.getAffectedUsers(),
                row.getStatus(),
                row.getLastSeenAt()
        )).toList();
        return new PageResult(total == null ? 0 : total, items);
    }

    public record PageResult(long total, List<Item> items) {
    }

    public record Item(
            Long id,
            String errorType,
            String errorMessage,
            String culprit,
            Long occurrenceCount,
            Long affectedUsers,
            String status,
            OffsetDateTime lastSeenAt
    ) {
    }

    public Detail detail(String appKey, long issueId) {
        ObsProject obsProject = projectMapper.selectOne(
                new LambdaQueryWrapper<ObsProject>().eq(ObsProject::getAppKey, appKey)
        );
        if (obsProject == null) {
            return null;
        }
        ObsIssue issue = issueMapper.selectOne(
                new LambdaQueryWrapper<ObsIssue>()
                        .eq(ObsIssue::getId, issueId)
                        .eq(ObsIssue::getProjectId, obsProject.getId())
        );
        if (issue == null) {
            return null;
        }
        ObsErrorEvent event = eventMapper.selectOne(
                new LambdaQueryWrapper<ObsErrorEvent>()
                        .eq(ObsErrorEvent::getIssueId, issueId)
                        .orderByDesc(ObsErrorEvent::getId)
                        .last("limit 1")
        );

        return new Detail(
                issue.getId(),
                issue.getErrorType(),
                issue.getErrorMessage(),
                issue.getCulprit(),
                issue.getOccurrenceCount(),
                issue.getAffectedUsers(),
                issue.getStatus(),
                event == null ? null : event.getRawStack(),
                event == null ? null : event.getResolvedFrames(),
                event == null ? null : event.getBreadcrumbs()
        );
    }

    public record Detail(
            Long id,
            String errorType,
            String errorMessage,
            String culprit,
            Long occurrenceCount,
            Long affectedUsers,
            String status,
            String rawStack,
            String resolvedFrames,
            String breadcrumbs
    ) {
    }

    public ObsPerfMetricMapper.Vitals vitals(String appKey) {
        ObsProject project = projectMapper.selectOne(
                new LambdaQueryWrapper<ObsProject>().eq(ObsProject::getAppKey, appKey)
        );
        if (project == null) {
            return null;
        }
        return perfMetricMapper.vitals(project.getId());
    }

    public boolean resolve(String appKey, long issueId, String note) {
        ObsProject project = projectMapper.selectOne(
                new LambdaQueryWrapper<ObsProject>().eq(ObsProject::getAppKey, appKey)
        );
        if (project == null) {
            return false;
        }
        ObsIssue issue = issueMapper.selectOne(
                new LambdaQueryWrapper<ObsIssue>()
                        .eq(ObsIssue::getId, issueId)
                        .eq(ObsIssue::getProjectId, project.getId())
        );
        if (issue == null) {
            return false;
        }
        issue.setStatus("RESOLVED");
        issue.setResolutionNote(note);
        issueMapper.updateById(issue);

        Long eventId = eventMapper.latestEventId(issueId);
        if (eventId != null) {
            aiServiceClient.embedEvent(eventId);   // 异步写回向量，失败不影响 resolve
        }
        return true;
    }

    public List<ObsErrorEventMapper.HourlyCount> hourlyCounts(String appKey) {
        ObsProject project = projectMapper.selectOne(
                new LambdaQueryWrapper<ObsProject>().eq(ObsProject::getAppKey, appKey)
        );
        if (project == null) {
            return null;
        }
        return eventMapper.hourlyCounts(project.getId());
    }

    public Context context(long eventId) {
        ObsErrorEvent event = eventMapper.selectById(eventId);
        if (event == null) {
            return null;
        }
        ObsIssue issue = issueMapper.selectById(event.getIssueId());
        if (issue == null) {
            return null;
        }
        return new Context(
                event.getProjectId(),
                event.getIssueId(),
                issue.getErrorType(),
                issue.getErrorMessage(),
                event.getResolvedFrames(),
                event.getBreadcrumbs()
        );
    }

    public record Context(
            Long projectId,
            Long issueId,
            String errorType,
            String message,
            String resolvedFrames,
            String breadcrumbs
    ) {
    }

    public Long diagnoseEventId(String appKey, long issueId){
        ObsProject project = projectMapper.selectOne(
                new LambdaQueryWrapper<ObsProject>()
                        .eq(ObsProject::getAppKey,appKey)
        );
        if (project == null) {
            return null;
        }
        ObsIssue issue = issueMapper.selectOne(
                new LambdaQueryWrapper<ObsIssue>()
                        .eq(ObsIssue::getId, issueId)
                        .eq(ObsIssue::getProjectId, project.getId())
        );
        if (issue == null) {
            return null;
        }
        return eventMapper.latestEventId(issueId);
        }
    }
