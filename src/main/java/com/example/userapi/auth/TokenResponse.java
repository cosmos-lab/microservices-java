package com.example.userapi.auth;

/**
 * Token pair. {@code expiresIn} and {@code refreshExpiresIn} are lifetimes in seconds. The refresh
 * token is rotated on every use, so clients must replace the one they hold with the one returned here.
 */
public record TokenResponse(
    String tokenType, String accessToken, long expiresIn, String refreshToken, long refreshExpiresIn) {

  @Override
  public String toString() {
    return "TokenResponse[tokenType=" + tokenType + ", tokens=***]";
  }
}
