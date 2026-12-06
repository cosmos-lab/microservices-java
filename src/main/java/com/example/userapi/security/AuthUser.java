package com.example.userapi.security;

import java.security.Principal;
import java.util.List;
import java.util.Set;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/** The authenticated caller, rebuilt from a verified access token on every request. */
public final class AuthUser implements Principal {

  public static final String ADMIN_ROLE = "ADMIN";

  private final Long id;
  private final String username;
  private final Set<String> roles;

  public AuthUser(Long id, String username, Set<String> roles) {
    this.id = id;
    this.username = username;
    this.roles = Set.copyOf(roles);
  }

  public Long getId() {
    return id;
  }

  public String getUsername() {
    return username;
  }

  public Set<String> getRoles() {
    return roles;
  }

  public boolean isAdmin() {
    return roles.contains(ADMIN_ROLE);
  }

  public List<GrantedAuthority> getAuthorities() {
    return roles.stream().<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role)).toList();
  }

  @Override
  public String getName() {
    return username;
  }

  @Override
  public String toString() {
    return username;
  }
}
