package com.example.userapi.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** Every field is optional; a missing (null) field means "leave unchanged". */
public record UpdateUserRequest(
    @Email @Size(max = 255) @Nullable String email,
    @Size(min = 8, max = 72, message = "must be between 8 and 72 characters") @Nullable String password,
    @Nullable Set<@NotNull Role> roles,
    @Nullable Boolean enabled) {}
