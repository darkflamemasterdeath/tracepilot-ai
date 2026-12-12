package com.tracePilot.javaService.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tracePilot.javaService.entity.ObsProject;
import com.tracePilot.javaService.mapper.ObsProjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/** 项目管理：列表给切换器，创建时自助签发 appKey/appSecret——使用者不碰数据库 */
@RestController
@RequestMapping("/api/v1/projects")
public class ProjectController {

    @Autowired
    ObsProjectMapper projectMapper;

    private static final SecureRandom RANDOM = new SecureRandom();

    @GetMapping
    public List<ProjectItem> list(HttpServletRequest request) {
        // 用户↔项目的关联就在这：只看归属自己的项目
        Long uid = (Long) request.getAttribute("uid");
        return projectMapper.selectList(
                        new LambdaQueryWrapper<ObsProject>().eq(ObsProject::getOwnerId, uid))
                .stream()
                .map(p -> new ProjectItem(p.getId(), p.getName(), p.getAppKey()))
                .toList();
    }

    /**
     * 自助创建项目：后端生成凭证，secret 只在本次响应出现一次（库里仅存 SHA-256 哈希）。
     * 接入方把返回的 appKey/appSecret 抄进 vite.config 与 SDK init 即可，无需人工登记。
     */
    @PostMapping
    public ResponseEntity<?> create(@RequestBody Map<String, String> body, HttpServletRequest request)
            throws NoSuchAlgorithmException {
        String name = body.getOrDefault("name", "").trim();
        if (name.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "项目名不能为空"));
        }
        String appKey = "p" + randomHex(4);   // 8 位 hex，短好抄
        String appSecret = randomHex(16);      // 32 位随机 secret

        ObsProject project = new ObsProject();
        project.setName(name);
        project.setAppKey(appKey);
        project.setAppSecretHash(sha256(appSecret));
        // 归属人 = 当前登录用户（表上 owner_id 是 NOT NULL，这也是用户↔项目的关联键）
        project.setOwnerId((Long) request.getAttribute("uid"));
        projectMapper.insert(project);

        return ResponseEntity.ok(Map.of(
                "id", project.getId(),
                "name", name,
                "appKey", appKey,
                "appSecret", appSecret   // 只此一次，过时不候
        ));
    }

    private static String randomHex(int numBytes) {
        byte[] buf = new byte[numBytes];
        RANDOM.nextBytes(buf);
        return HexFormat.of().formatHex(buf);
    }

    private static String sha256(String text) throws NoSuchAlgorithmException {
        return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
    }

    public record ProjectItem(Long id, String name, String appKey) {
    }
}
