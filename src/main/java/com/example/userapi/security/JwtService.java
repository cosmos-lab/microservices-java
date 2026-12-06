package com.example.userapi.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.time.Instant;
import java.util.Collection;
import java.util.Date;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Issues and verifies short-lived, HMAC-signed access tokens. */
@Component
public class JwtService {

  static final String CLAIM_UID = "uid";
  static final String CLAIM_ROLES = "roles";
  static final String CLAIM_TYPE = "typ";
  static final String TYPE_ACCESS = "access";

  private static final int MIN_KEY_BYTES = 32;
  private static final Logger LOG = LoggerFactory.getLogger(JwtService.class);

  private final SecretKey key;
  private final JwtProperties properties;

  public JwtService(JwtProperties properties) {
    byte[] keyBytes = Decoders.BASE64.decode(properties.secret());
    if (keyBytes.length < MIN_KEY_BYTES) {
      throw new IllegalStateException(
          "app.jwt.secret must be Base64 and decode to at least 32 bytes (generate: openssl rand -base64 48)");
    }
    this.key = Keys.hmacShaKeyFor(keyBytes);
    this.properties = properties;
  }

  public String createAccessToken(Long userId, String username, Collection<String> roles) {
    Instant now = Instant.now();
    return Jwts.builder()
        .id(UUID.randomUUID().toString())
        .issuer(properties.issuer())
        .subject(username)
        .claim(CLAIM_UID, userId)
        .claim(CLAIM_ROLES, roles.stream().sorted().toList())
        .claim(CLAIM_TYPE, TYPE_ACCESS)
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plus(properties.accessTokenTtl())))
        .signWith(key)
        .compact();
  }

  /**
   * Verifies signature, issuer, expiry and token type.
   *
   * @return the caller, or empty if the token is missing, forged, expired or not an access token
   */
  public Optional<AuthUser> verifyAccessToken(String token) {
    try {
      Claims claims =
          Jwts.parser()
              .verifyWith(key)
              .requireIssuer(properties.issuer())
              .build()
              .parseSignedClaims(token)
              .getPayload();

      if (!TYPE_ACCESS.equals(claims.get(CLAIM_TYPE))) {
        return Optional.empty();
      }
      Object uid = claims.get(CLAIM_UID);
      String username = claims.getSubject();
      if (!(uid instanceof Number number) || username == null) {
        return Optional.empty();
      }
      return Optional.of(new AuthUser(number.longValue(), username, extractRoles(claims.get(CLAIM_ROLES))));
    } catch (JwtException | IllegalArgumentException ex) {
      LOG.debug("Rejected access token: {}", ex.getClass().getSimpleName());
      return Optional.empty();
    }
  }

  private static Set<String> extractRoles(Object raw) {
    if (raw instanceof Collection<?> collection) {
      return collection.stream().map(String::valueOf).collect(Collectors.toUnmodifiableSet());
    }
    return Set.of();
  }
}
