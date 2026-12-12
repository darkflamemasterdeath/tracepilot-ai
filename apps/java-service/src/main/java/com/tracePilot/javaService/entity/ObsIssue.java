package com.tracePilot.javaService.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("obs_issue")
public class ObsIssue {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long projectId;
    private String fingerprint;
    private String errorType;
    private String errorMessage;
    private String culprit;
    private Long occurrenceCount;
    private Long affectedUsers;
    private String status;
    private String resolutionNote;
    private OffsetDateTime firstSeenAt;
    private OffsetDateTime lastSeenAt;
}
