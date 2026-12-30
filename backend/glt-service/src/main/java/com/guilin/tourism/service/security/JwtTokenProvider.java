package com.guilin.tourism.service.security;

import com.guilin.tourism.common.security.LoginUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * JWT 签发与解析。
 *
 * <p>无状态鉴权：登录成功后签发 token，前端放在 Authorization: Bearer 头里，
 * 服务端不存 session，方便横向扩容（后续要强制下线时再加一层 Redis 黑名单）。</p>
 */
@Component
public class JwtTokenProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtTokenProvider.class);

    private final SecretKey key;
    private final long expireSeconds;

    public JwtTokenProvider(@Value("${glt.security.jwt-secret}") String secret,
                            @Value("${glt.security.jwt-expire-seconds:28800}") long expireSeconds) {
        // HS256 要求密钥不少于 256 位，配置里给了足够长的默认值
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expireSeconds = expireSeconds;
    }

    public long getExpireSeconds() {
        return expireSeconds;
    }

    public String createToken(LoginUser user) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + expireSeconds * 1000);
        return Jwts.builder()
                .subject(String.valueOf(user.getUserId()))
                .claim("username", user.getUsername())
                .claim("nickname", user.getNickname())
                .claim("userType", user.getUserType())
                .claim("roleCode", user.getRoleCode())
                .claim("roleName", user.getRoleName())
                .claim("dataScope", user.getDataScope())
                .claim("spotId", user.getSpotId())
                .claim("spotName", user.getSpotName())
                .claim("ownerId", user.getOwnerId())
                .claim("permissions", user.getPermissions())
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /** 解析 token，失败（过期 / 篡改 / 格式错）返回 null，由过滤器决定是否放行匿名请求 */
    @SuppressWarnings("unchecked")
    public LoginUser parseToken(String token) {
        try {
            Claims claims = Jwts.parser().verifyWith(key).build()
                    .parseSignedClaims(token).getPayload();
            LoginUser user = new LoginUser();
            user.setUserId(Long.valueOf(claims.getSubject()));
            user.setUsername(claims.get("username", String.class));
            user.setNickname(claims.get("nickname", String.class));
            user.setUserType(claims.get("userType", Integer.class));
            user.setRoleCode(claims.get("roleCode", String.class));
            user.setRoleName(claims.get("roleName", String.class));
            user.setDataScope(claims.get("dataScope", Integer.class));
            Object spotId = claims.get("spotId");
            user.setSpotId(spotId == null ? null : Long.valueOf(String.valueOf(spotId)));
            user.setSpotName(claims.get("spotName", String.class));
            Object ownerId = claims.get("ownerId");
            user.setOwnerId(ownerId == null ? null : Long.valueOf(String.valueOf(ownerId)));
            List<String> permissions = claims.get("permissions", List.class);
            user.setPermissions(permissions == null ? new ArrayList<>() : new ArrayList<>(permissions));
            return user;
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("token 解析失败：{}", e.getMessage());
            return null;
        }
    }
}