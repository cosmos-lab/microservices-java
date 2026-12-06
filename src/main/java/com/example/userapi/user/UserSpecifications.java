package com.example.userapi.user;

import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.domain.Specification;

/** Type-safe query fragments built on the generated JPA static metamodel ({@code User_}). */
public final class UserSpecifications {

  private UserSpecifications() {}

  /** Case-insensitive "contains" match on username or email; no filter when the query is blank. */
  public static Specification<User> matches(@Nullable String query) {
    if (query == null || query.isBlank()) {
      return (root, criteria, builder) -> builder.conjunction();
    }
    String pattern = "%" + escapeLike(query.trim().toLowerCase(Locale.ROOT)) + "%";
    return (root, criteria, builder) ->
        builder.or(
            builder.like(builder.lower(root.get(User_.username)), pattern, '\\'),
            builder.like(builder.lower(root.get(User_.email)), pattern, '\\'));
  }

  private static String escapeLike(String value) {
    return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }
}
