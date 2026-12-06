package com.example.userapi.auth;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public endpoints (no access token needed): they are how you obtain one. */
@RestController
@RequestMapping("/auth")
@Tag(name = "Authentication")
public class AuthController {

  private final AuthService authService;

  public AuthController(AuthService authService) {
    this.authService = authService;
  }

  /** Username + password -> access token + refresh token. */
  @PostMapping("/sign")
  public ResponseEntity<TokenResponse> signIn(@Valid @RequestBody SignInRequest request) {
    return noStore(authService.signIn(request));
  }

  /** Refresh token -> new access token (+ rotated refresh token). */
  @PostMapping("/token")
  public ResponseEntity<TokenResponse> token(@Valid @RequestBody TokenRequest request) {
    return noStore(authService.refresh(request));
  }

  private static ResponseEntity<TokenResponse> noStore(TokenResponse body) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
  }
}
