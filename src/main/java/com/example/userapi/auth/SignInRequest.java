package com.example.userapi.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SignInRequest(@NotBlank @Size(max = 100) String username, @NotBlank @Size(max = 128) String password) {

  /** Keeps the password out of logs. */
  @Override
  public String toString() {
    return "SignInRequest[username=" + username + ", password=***]";
  }
}
