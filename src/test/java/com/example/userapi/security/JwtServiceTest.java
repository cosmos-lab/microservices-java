package com.example.userapi.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

  private static final String SECRET = Base64.getEncoder().encodeToString(filled(32, 1));
  private static final String OTHER_SECRET = Base64.getEncoder().encodeToString(filled(32, 2));

  private static byte[] filled(int length, int value) {
    byte[] bytes = new byte[length];
    Arrays.fill(bytes, (byte) value);
    return bytes;
  }

  private static JwtService service(String secret, String issuer, Duration accessTtl) {
    return new JwtService(new JwtProperties(secret, issuer, accessTtl, Duration.ofDays(7)));
  }

  private static JwtService service() {
    return service(SECRET, "user-api", Duration.ofMinutes(15));
  }

  @Test
  void roundTrip_returnsTheSameIdentity() {
    String token = service().createAccessToken(42L, "alice", List.of("USER", "ADMIN"));

    AuthUser user = service().verifyAccessToken(token).orElseThrow();

    assertThat(user.getId()).isEqualTo(42L);
    assertThat(user.getUsername()).isEqualTo("alice");
    assertThat(user.getRoles()).containsExactlyInAnyOrder("ADMIN", "USER");
    assertThat(user.isAdmin()).isTrue();
  }

  @Test
  void rejectsTokenSignedWithAnotherKey() {
    String forged = service(OTHER_SECRET, "user-api", Duration.ofMinutes(15)).createAccessToken(1L, "x", List.of("ADMIN"));

    assertThat(service().verifyAccessToken(forged)).isEmpty();
  }

  @Test
  void rejectsExpiredToken() {
    String expired = service(SECRET, "user-api", Duration.ofSeconds(-30)).createAccessToken(1L, "x", List.of("USER"));

    assertThat(service().verifyAccessToken(expired)).isEmpty();
  }

  @Test
  void rejectsTokenFromAnotherIssuer() {
    String token = service(SECRET, "someone-else", Duration.ofMinutes(15)).createAccessToken(1L, "x", List.of("USER"));

    assertThat(service().verifyAccessToken(token)).isEmpty();
  }

  @Test
  void rejectsTamperedPayload() {
    String alice = service().createAccessToken(1L, "alice", List.of("USER"));
    String bobAdmin = service().createAccessToken(2L, "bob", List.of("ADMIN"));
    String[] a = alice.split("\\.");
    String[] b = bobAdmin.split("\\.");

    // Bob's (admin) payload glued onto Alice's header + signature must not verify.
    String forged = a[0] + "." + b[1] + "." + a[2];

    assertThat(service().verifyAccessToken(forged)).isEmpty();
  }

  @Test
  void rejectsGarbage() {
    assertThat(service().verifyAccessToken("")).isEmpty();
    assertThat(service().verifyAccessToken("abc")).isEmpty();
    assertThat(service().verifyAccessToken("a.b.c")).isEmpty();
  }

  @Test
  void refusesToStartWithAWeakSecret() {
    String weak = Base64.getEncoder().encodeToString(filled(16, 1));

    assertThatThrownBy(() -> service(weak, "user-api", Duration.ofMinutes(15)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("32 bytes");
  }
}
