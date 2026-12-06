package com.example.userapi.user;

import com.example.userapi.common.PageResponse;
import com.example.userapi.config.OpenApiConfig;
import com.example.userapi.security.AuthUser;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Every endpoint requires a valid access token (enforced by the security filter chain). On top of
 * that: create/list/delete are ADMIN only; get/update are ADMIN or the user themselves.
 */
@RestController
@RequestMapping("/user")
@Tag(name = "User")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class UserController {

  private final UserService userService;

  public UserController(UserService userService) {
    this.userService = userService;
  }

  @PostMapping
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<UserResponse> create(@Valid @RequestBody CreateUserRequest request) {
    UserResponse created = userService.create(request);
    URI location =
        ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri();
    return ResponseEntity.created(location).body(created);
  }

  @GetMapping("/{id}")
  @PreAuthorize("hasRole('ADMIN') or #id == principal.id")
  public UserResponse get(@PathVariable Long id) {
    return userService.get(id);
  }

  @GetMapping
  @PreAuthorize("hasRole('ADMIN')")
  public PageResponse<UserResponse> list(
      @RequestParam(name = "q", required = false) String query,
      @PageableDefault(size = 20, sort = "id") Pageable pageable) {
    return userService.list(query, pageable);
  }

  @PutMapping("/{id}")
  @PreAuthorize("hasRole('ADMIN') or #id == principal.id")
  public UserResponse update(
      @PathVariable Long id,
      @Valid @RequestBody UpdateUserRequest request,
      @AuthenticationPrincipal AuthUser actor) {
    return userService.update(id, request, actor.getId(), actor.isAdmin());
  }

  @DeleteMapping("/{id}")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<Void> delete(@PathVariable Long id, @AuthenticationPrincipal AuthUser actor) {
    userService.delete(id, actor.getId());
    return ResponseEntity.noContent().build();
  }
}
