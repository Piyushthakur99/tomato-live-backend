package com.tomato.live;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

@Service
public class JwtService {
  private final SecretKey key;
  public JwtService(@Value("${app.jwt-secret}") String secret) {
    byte[] bytes=secret.getBytes(StandardCharsets.UTF_8);
    if(bytes.length<32)throw new IllegalArgumentException("JWT_SECRET must contain at least 32 bytes");
    key=Keys.hmacShaKeyFor(bytes);
  }
  public String createToken(UserAccount u){
    return Jwts.builder().subject(u.getId().toString()).claim("email",u.getEmail()).claim("role",u.getRole().name())
      .issuedAt(Date.from(Instant.now())).expiration(Date.from(Instant.now().plusSeconds(86400))).signWith(key).compact();
  }
  public Claims parse(String token){ return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload(); }
}
