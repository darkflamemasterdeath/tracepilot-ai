package com.tracePilot.javaService.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tracePilot.javaService.entity.ObsProject;
import com.tracePilot.javaService.entity.ObsReleaseSourceMap;
import com.tracePilot.javaService.mapper.ObsProjectMapper;
import com.tracePilot.javaService.mapper.ObsReleaseSourceMapMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Service
public class SourceMapService {
    @Autowired
    ObsProjectMapper obsProjectMapper;
    @Autowired
    ObsReleaseSourceMapMapper sourceMapMapper;

    public boolean upload(String appKey, String appSecret, String release, String fileName, MultipartFile file)
            throws NoSuchAlgorithmException, IOException {
        ObsProject obsProject = obsProjectMapper.selectOne(
                new LambdaQueryWrapper<ObsProject>().eq(ObsProject::getAppKey, appKey)
        );
        if (obsProject == null || !sha256(appSecret.getBytes(StandardCharsets.UTF_8)).equals(obsProject.getAppSecretHash())) {
            return false;
        }

        String safeName = Path.of(fileName).getFileName().toString();
        Path dir = Path.of("data", "sourcemaps", String.valueOf(obsProject.getId()), release);
        Files.createDirectories(dir);

        byte[] bytes = file.getBytes();
        Path target = dir.resolve(safeName);
        Files.write(target, bytes);

        String fileSha256 = sha256(bytes);
        ObsReleaseSourceMap existing = sourceMapMapper.selectOne(
                new LambdaQueryWrapper<ObsReleaseSourceMap>()
                        .eq(ObsReleaseSourceMap::getProjectId, obsProject.getId())
                        .eq(ObsReleaseSourceMap::getReleaseVersion, release)
                        .eq(ObsReleaseSourceMap::getFileName, safeName)
        );
        if (existing != null) {
            existing.setStoragePath(target.toString());
            existing.setSha256(fileSha256);
            existing.setFileSizeBytes((long) bytes.length);
            sourceMapMapper.updateById(existing);
        } else {
            ObsReleaseSourceMap row = new ObsReleaseSourceMap();
            row.setProjectId(obsProject.getId());
            row.setReleaseVersion(release);
            row.setFileName(safeName);
            row.setStoragePath(target.toString());
            row.setSha256(fileSha256);
            row.setFileSizeBytes((long) bytes.length);
            sourceMapMapper.insert(row);
        }
        return true;
    }

    private static String sha256(byte[] bytes) throws NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }
}
