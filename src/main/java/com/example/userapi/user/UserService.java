package com.example.userapi.user;

import com.example.userapi.common.BadRequestException;
import com.example.userapi.common.ConflictException;
import com.example.userapi.common.PageResponse;
import com.example.userapi.common.ResourceNotFoundException;
import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class UserService {

  /** Only these properties may be used for sorting (never the password hash). */
  private static final Set<String> SORTABLE = Set.of("id", "username", "email", "enabled", "createdAt", "updatedAt");

  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  private final UserMapper userMapper;
  private final ApplicationEventPublisher events;

  public UserService(
      UserRepository userRepository,
      PasswordEncoder passwordEncoder,
      UserMapper userMapper,
      ApplicationEventPublisher events) {
    this.userRepository = userRepository;
    this.passwordEncoder = passwordEncoder;
    this.userMapper = userMapper;
    this.events = events;
  }

  public UserResponse get(Long id) {
    return userMapper.toResponse(find(id));
  }

  public PageResponse<UserResponse> list(@Nullable String query, Pageable pageable) {
    for (Sort.Order order : pageable.getSort()) {
      if (!SORTABLE.contains(order.getProperty())) {
        throw new BadRequestException("Unsupported sort property: " + order.getProperty());
      }
    }
    return PageResponse.from(userRepository.findAll(UserSpecifications.matches(query), pageable).map(userMapper::toResponse));
  }

  @Transactional
  public UserResponse create(CreateUserRequest request) {
    String username = normalize(request.username());
    String email = normalize(request.email());
    if (userRepository.existsByUsername(username)) {
      throw new ConflictException("Username already taken");
    }
    if (userRepository.existsByEmail(email)) {
      throw new ConflictException("Email already registered");
    }
    Set<Role> roles = request.roles() == null || request.roles().isEmpty() ? Set.of(Role.USER) : request.roles();
    User saved = userRepository.save(new User(username, email, passwordEncoder.encode(request.password()), roles));
    return userMapper.toResponse(saved);
  }

  /**
   * Admins may change anyone; other users only themselves, and never their own roles or enabled flag.
   * Changing a password or disabling an account revokes the user's refresh tokens.
   */
  @Transactional
  public UserResponse update(Long id, UpdateUserRequest request, Long actorId, boolean actorIsAdmin) {
    if (!actorIsAdmin && (request.roles() != null || request.enabled() != null)) {
      throw new AccessDeniedException("Only administrators can change roles or enabled status");
    }
    if (id.equals(actorId)) {
      boolean dropsAdmin = request.roles() != null && !request.roles().contains(Role.ADMIN);
      if (dropsAdmin || Boolean.FALSE.equals(request.enabled())) {
        throw new BadRequestException("You cannot remove your own admin role or disable your own account");
      }
    }

    User user = find(id);
    boolean revokeTokens = false;

    if (request.email() != null) {
      String email = normalize(request.email());
      if (userRepository.existsByEmailAndIdNot(email, id)) {
        throw new ConflictException("Email already registered");
      }
      user.setEmail(email);
    }
    if (request.password() != null) {
      user.setPasswordHash(passwordEncoder.encode(request.password()));
      revokeTokens = true;
    }
    if (request.roles() != null) {
      if (request.roles().isEmpty()) {
        throw new BadRequestException("roles must contain at least one role");
      }
      user.replaceRoles(request.roles());
    }
    if (request.enabled() != null) {
      user.setEnabled(request.enabled());
      revokeTokens = revokeTokens || !request.enabled();
    }
    user.touch();

    if (revokeTokens) {
      events.publishEvent(new UserSecurityChangedEvent(id));
    }
    return userMapper.toResponse(user);
  }

  @Transactional
  public void delete(Long id, Long actorId) {
    if (id.equals(actorId)) {
      throw new BadRequestException("You cannot delete your own account");
    }
    userRepository.delete(find(id));
  }

  private User find(Long id) {
    return userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("User " + id + " not found"));
  }

  private static String normalize(String value) {
    return value.trim().toLowerCase(Locale.ROOT);
  }
}
