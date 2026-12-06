package com.example.userapi.user;

/**
 * Published when a user's password changes or the account is disabled, so that existing refresh
 * tokens can be revoked without the user package depending on the auth package.
 */
public record UserSecurityChangedEvent(Long userId) {}
