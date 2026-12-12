package com.tracePilot.javaService.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("obs_error_event")
public class ObsErrorEvent {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long issueId;
    private Long projectId;
    private String resolvedFrames;
    private String releaseVersion;
    private String sessionId;
    private String userIdentifier;
    private String pageUrl;
    private String rawStack;
    private String breadcrumbs;
    private OffsetDateTime occurredAt;
    private OffsetDateTime createdAt;
}
