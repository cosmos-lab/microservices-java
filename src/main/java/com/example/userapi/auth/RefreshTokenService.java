package com.example.userapi.auth;

import com.example.userapi.common.InvalidTokenException;
import com.example.userapi.security.JwtProperties;
import com.example.userapi.user.User;
import com.example.userapi.user.UserRepository;
import com.example.userapi.user.UserSecurityChangedEvent;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Opaque, rotating refresh tokens: 256 random bits, stored only as a SHA-256 hash. Every use revokes
 * the presented token and issues a new one. Presenting an already-used token is treated as theft:
 * all of that user's refresh tokens are revoked.
 */
@Service
public class RefreshTokenService {

  private static final int TOKEN_BYTES = 32;
  private static final SecureRandom RANDOM = new SecureRandom();

  /** A freshly issued token. {@code token} is the only copy of the raw value. */
  public record Issued(String token, Instant expiresAt) {}

  /** Result of a successful rotation. */
  public record Rotation(User user, Issued refreshToken) {}

  private final RefreshTokenRepository refreshTokens;
  private final UserRepository users;
  private final JwtProperties properties;

  public RefreshTokenService(RefreshTokenRepository refreshTokens, UserRepository users, JwtProperties properties) {
    this.refreshTokens = refreshTokens;
    this.users = users;
    this.properties = properties;
  }

  @Transactional
  public Issued issue(Long userId) {
    byte[] bytes = new byte[TOKEN_BYTES];
    RANDOM.nextBytes(bytes);
    String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

    Instant now = Instant.now();
    Instant expiresAt = now.plus(properties.refreshTokenTtl());
    refreshTokens.save(new RefreshToken(users.getReferenceById(userId), sha256(raw), expiresAt, now));
    return new Issued(raw, expiresAt);
  }

  /**
   * Validates and consumes a refresh token and issues its replacement. {@code noRollbackFor} matters:
   * the "revoke everything on reuse" update must be committed even though we then throw.
   */
  @Transactional(noRollbackFor = InvalidTokenException.class)
  public Rotation rotate(String rawToken) {
    RefreshToken stored = refreshTokens.findByTokenHash(sha256(rawToken)).orElseThrow(InvalidTokenException::new);
    User user = stored.getUser();

    if (stored.getExpiresAt().isBefore(Instant.now()) || !user.isEnabled()) {
      throw new InvalidTokenException();
    }
    if (refreshTokens.revokeIfActive(stored.getId()) == 0) {
      // Already used (or lost a race): assume the token leaked and kill every session of this user.
      refreshTokens.revokeAllForUser(user.getId());
      throw new InvalidTokenException();
    }
    return new Rotation(user, issue(user.getId()));
  }

  /** Runs inside the publisher's transaction, so revocation commits atomically with the user change. */
  @EventListener
  @Transactional
  public void onUserSecurityChanged(UserSecurityChangedEvent event) {
    refreshTokens.revokeAllForUser(event.userId());
  }

  @Scheduled(cron = "0 0 3 * * *")
  @Transactional
  public void purgeExpired() {
    refreshTokens.deleteExpiredBefore(Instant.now().minus(Duration.ofDays(1)));
  }

  private static String sha256(String value) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 is not available", ex);
    }
  }
}
