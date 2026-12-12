package com.tracePilot.javaService.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("obs_project")
public class ObsProject {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String appKey;
    private String appSecretHash;
    private Long ownerId;
}
