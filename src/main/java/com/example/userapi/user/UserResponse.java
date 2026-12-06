package com.example.userapi.user;

import java.time.Instant;
import java.util.Set;

/** What the API returns for a user. Never contains the password hash. */
public record UserResponse(
    Long id,
    String username,
    String email,
    Set<Role> roles,
    boolean enabled,
    Instant createdAt,
    Instant updatedAt) {}
