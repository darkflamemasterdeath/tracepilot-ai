package com.tracePilot.javaService.entity;


import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("obs_release_sourcemap")
public class ObsReleaseSourceMap {
    @TableId(type = IdType.AUTO)
    private  Long id;
    private Long projectId;
    private String releaseVersion;
    private String fileName;
    private String storagePath;
    private String sha256;
    private Long fileSizeBytes;
}
