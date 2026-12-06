package com.example.userapi.auth;

import com.example.userapi.security.JwtProperties;
import com.example.userapi.security.JwtService;
import com.example.userapi.user.Role;
import com.example.userapi.user.User;
import com.example.userapi.user.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;

/**
 * Deliberately not {@code @Transactional}: token rotation manages its own transaction so that the
 * "revoke all on reuse" update still commits when the request is rejected.
 */
@Service
public class AuthService {

  private final AuthenticationManager authenticationManager;
  private final UserRepository userRepository;
  private final JwtService jwtService;
  private final RefreshTokenService refreshTokenService;
  private final JwtProperties properties;

  public AuthService(
      AuthenticationManager authenticationManager,
      UserRepository userRepository,
      JwtService jwtService,
      RefreshTokenService refreshTokenService,
      JwtProperties properties) {
    this.authenticationManager = authenticationManager;
    this.userRepository = userRepository;
    this.jwtService = jwtService;
    this.refreshTokenService = refreshTokenService;
    this.properties = properties;
  }

  /** Username + password in, access token + refresh token out. Throws on bad credentials / disabled user. */
  public TokenResponse signIn(SignInRequest request) {
    String username = request.username().trim().toLowerCase(Locale.ROOT);
    authenticationManager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(username, request.password()));

    User user =
        userRepository.findByUsername(username).orElseThrow(() -> new BadCredentialsException("Bad credentials"));
    return buildResponse(user, refreshTokenService.issue(user.getId()));
  }

  /** Refresh token in, new access token (and rotated refresh token) out. */
  public TokenResponse refresh(TokenRequest request) {
    RefreshTokenService.Rotation rotation = refreshTokenService.rotate(request.refreshToken());
    return buildResponse(rotation.user(), rotation.refreshToken());
  }

  private TokenResponse buildResponse(User user, RefreshTokenService.Issued refreshToken) {
    String accessToken =
        jwtService.createAccessToken(
            user.getId(), user.getUsername(), user.getRoles().stream().map(Role::name).toList());
    return new TokenResponse(
        "Bearer",
        accessToken,
        properties.accessTokenTtl().toSeconds(),
        refreshToken.token(),
        Duration.between(Instant.now(), refreshToken.expiresAt()).toSeconds());
  }
}
