package com.tracePilot.javaService.controller;


import com.tracePilot.javaService.mapper.ObsErrorEventMapper;
import com.tracePilot.javaService.mapper.ObsPerfMetricMapper;
import com.tracePilot.javaService.service.IssueQueryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/metrics")
public class MetricsController {

    @Autowired
    IssueQueryService  issueQueryService;


    @GetMapping("/vitals")
    public ResponseEntity<ObsPerfMetricMapper.Vitals> vitals(@RequestParam String appKey){
        ObsPerfMetricMapper.Vitals vitals = issueQueryService.vitals(appKey);
        if (vitals == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(vitals);
    }

    @GetMapping("/errors")
    public ResponseEntity<List<ObsErrorEventMapper.HourlyCount>> errors(@RequestParam String appKey) {
        List<ObsErrorEventMapper.HourlyCount> counts = issueQueryService.hourlyCounts(appKey);
        if (counts == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(counts);
    }
}
