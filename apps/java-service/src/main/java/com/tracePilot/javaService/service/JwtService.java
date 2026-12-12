package com.tracePilot.javaService.service;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/** 登录态令牌（JWT/HS256）：人通道的凭证，机器通道仍走 appKey */
@Component
public class JwtService {

    private final SecretKey key;
    private final long expiryMinutes;

    public JwtService(
            @Value("${tracepilot.jwt-secret}") String secret,
            @Value("${tracepilot.jwt-expiry-minutes:720}") long expiryMinutes
    ) {
        // HS256 的密钥就是一段共享字节，长度需 >= 32 字节
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expiryMinutes = expiryMinutes;
    }

    public String issue(String username, Long userId) {
        Date now = new Date();
        return Jwts.builder()
                .subject(username)
                .claim("uid", userId)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expiryMinutes * 60_000))
                .signWith(key)
                .compact();
    }

    /** 登录人：令牌里带的 uid 与用户名 */
    public record LoginUser(Long id, String username) {
    }

    /** 校验令牌并返回登录人；无效或过期返回 null */
    public LoginUser verify(String token) {
        try {
            var claims = Jwts.parser().verifyWith(key).build()
                    .parseSignedClaims(token)
                    .getPayload();
            return new LoginUser(claims.get("uid", Long.class), claims.getSubject());
        } catch (Exception e) {
            return null;
        }
    }
}
