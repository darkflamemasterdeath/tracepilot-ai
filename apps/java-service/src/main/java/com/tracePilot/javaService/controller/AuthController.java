package com.tracePilot.javaService.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tracePilot.javaService.entity.AuthUser;
import com.tracePilot.javaService.mapper.AuthUserMapper;
import com.tracePilot.javaService.service.JwtService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    @Autowired
    AuthUserMapper userMapper;

    @Autowired
    JwtService jwtService;

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> body) {
        String username = body.getOrDefault("username", "");
        String password = body.getOrDefault("password", "");
        AuthUser user = userMapper.selectOne(
                new LambdaQueryWrapper<AuthUser>().eq(AuthUser::getUsername, username)
        );
        if (user == null || !encoder.matches(password, user.getPasswordHash())) {
            return ResponseEntity.status(401).body(Map.of("error", "用户名或密码错误"));
        }
        return ResponseEntity.ok(sessionResponse(user));
    }

    /** 注册即登录：建号成功直接签发令牌，前端无需再走一次登录 */
    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody Map<String, String> body) {
        String username = body.getOrDefault("username", "").trim();
        String password = body.getOrDefault("password", "");
        if (username.length() < 2 || username.length() > 64) {
            return ResponseEntity.badRequest().body(Map.of("error", "用户名长度需在 2~64 之间"));
        }
        if (password.length() < 6) {
            return ResponseEntity.badRequest().body(Map.of("error", "密码至少 6 位"));
        }
        AuthUser existing = userMapper.selectOne(
                new LambdaQueryWrapper<AuthUser>().eq(AuthUser::getUsername, username)
        );
        if (existing != null) {
            return ResponseEntity.status(409).body(Map.of("error", "用户名已存在"));
        }
        AuthUser user = new AuthUser();
        user.setUsername(username);
        user.setPasswordHash(encoder.encode(password));
        user.setDisplayName(username);
        userMapper.insert(user);
        return ResponseEntity.ok(sessionResponse(user));
    }

    private Map<String, String> sessionResponse(AuthUser user) {
        return Map.of(
                "token", jwtService.issue(user.getUsername(), user.getId()),
                "username", user.getUsername(),
                "displayName", user.getDisplayName() == null ? user.getUsername() : user.getDisplayName()
        );
    }
}
