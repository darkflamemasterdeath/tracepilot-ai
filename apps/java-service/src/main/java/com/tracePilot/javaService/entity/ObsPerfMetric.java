package com.tracePilot.javaService.entity;


import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("obs_perf_metric")
public class ObsPerfMetric {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long projectId;
    private String releaseVersion;
    private String pageUrl;
    private Double lcpMs;
    private Double inpMs;
    private Double clsScore;
    private Double  fpsAvg;
    private OffsetDateTime recordedAt;
}
