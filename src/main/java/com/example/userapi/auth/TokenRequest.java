package com.example.userapi.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TokenRequest(@NotBlank @Size(max = 200) String refreshToken) {

  /** Keeps the token out of logs. */
  @Override
  public String toString() {
    return "TokenRequest[refreshToken=***]";
  }
}
