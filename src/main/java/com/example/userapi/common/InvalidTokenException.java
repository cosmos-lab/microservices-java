package com.example.userapi.common;

/** A refresh token is unknown, expired, revoked or belongs to a disabled user. Maps to HTTP 401. */
public class InvalidTokenException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public InvalidTokenException() {
    super("Invalid or expired refresh token");
  }
}
