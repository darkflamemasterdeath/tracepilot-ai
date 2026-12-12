package com.tracePilot.javaService.mapper;


import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tracePilot.javaService.entity.ObsPerfMetric;
import com.tracePilot.javaService.entity.ObsProject;
import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface  ObsPerfMetricMapper extends BaseMapper<ObsPerfMetric> {
    @Select("""
        SELECT
          percentile_cont(0.75) WITHIN GROUP (ORDER BY lcp_ms) AS p75Lcp,
          percentile_cont(0.95) WITHIN GROUP (ORDER BY lcp_ms) AS p95Lcp,
          percentile_cont(0.75) WITHIN GROUP (ORDER BY inp_ms) AS p75Inp,
          percentile_cont(0.75) WITHIN GROUP (ORDER BY cls_score) AS p75Cls
        FROM obs_perf_metric
        WHERE project_id = #{projectId}
        """)
    Vitals vitals(long projectId);

    @Data
    class Vitals {
        private Double p75Lcp;
        private Double p95Lcp;
        private Double p75Inp;
        private Double p75Cls;
    }




}
