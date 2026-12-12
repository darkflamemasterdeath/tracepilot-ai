package com.tracePilot.javaService.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

@Service
public class IngestService {

    @Autowired
    StringRedisTemplate stringRedisTemplate;

    @Autowired
    ObjectMapper objectMapper;

    public void batch(Map<String, Object> body, String appKey) {
        String json = objectMapper.writeValueAsString(body);
        stringRedisTemplate.opsForStream()
                .add(
                        StreamRecords.string(Map.of(
                                "payload", json,
                                "appKey", appKey
                        )).withStreamKey("stream:obs:ingest")
                );
    }
}
