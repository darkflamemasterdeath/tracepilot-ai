package com.tracePilot.javaService.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tracePilot.javaService.entity.ObsErrorEvent;
import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.time.OffsetDateTime;
import java.util.List;

@Mapper
public interface ObsErrorEventMapper extends BaseMapper<ObsErrorEvent> {

    @Select("""
        SELECT date_trunc('hour', occurred_at) AS hour,
               count(*) AS count
        FROM obs_error_event
        WHERE project_id = #{projectId}
        GROUP BY 1
        ORDER BY 1
        """)
    List<HourlyCount> hourlyCounts(long projectId);
    @Data
    class HourlyCount {
        private OffsetDateTime hour;
        private Long count;
    }

    @Select("SELECT id FROM obs_error_event WHERE issue_id = #{issueId} ORDER BY occurred_at DESC LIMIT 1")
    Long latestEventId(long issueId);
}
