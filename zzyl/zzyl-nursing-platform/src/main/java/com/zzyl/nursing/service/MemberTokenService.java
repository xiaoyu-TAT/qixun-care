package com.zzyl.nursing.service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import com.zzyl.nursing.domain.FamilyMember;

/**
 * 会员令牌只用于小程序，不携带管理端 Redis 会话标识。
 *
 * @author zzyl
 */
@Service
public class MemberTokenService
{
    private static final String AUDIENCE = "zzyl-member";
    private static final int MAX_HEADER_LENGTH = 4096;
    private final byte[] key;
    private final int minutes;

    public MemberTokenService(@Value("${token.secret}") String secret, @Value("${token.expireTime}") int minutes)
    {
        this.key = secret.getBytes(StandardCharsets.UTF_8);
        this.minutes = minutes;
    }

    public String issue(FamilyMember member)
    {
        Instant now = Instant.now();
        return Jwts.builder().setAudience(AUDIENCE).setIssuedAt(Date.from(now))
            .setExpiration(Date.from(now.plus(minutes, ChronoUnit.MINUTES)))
            .claim("userId", member.getId()).claim("nickName", member.getName())
            .signWith(SignatureAlgorithm.HS512, key).compact();
    }

    public Long readUserId(String authorization)
    {
        if (authorization == null || authorization.isBlank() || authorization.length() > MAX_HEADER_LENGTH)
        {
            return null;
        }
        String token = authorization.startsWith("Bearer ") ? authorization.substring(7) : authorization;
        try
        {
            Claims claims = Jwts.parser().setSigningKey(key).requireAudience(AUDIENCE)
                .parseClaimsJws(token).getBody();
            Long userId = claims.get("userId", Long.class);
            return claims.getExpiration() != null && userId != null && userId > 0 ? userId : null;
        }
        catch (JwtException | IllegalArgumentException ex)
        {
            return null;
        }
    }
}
