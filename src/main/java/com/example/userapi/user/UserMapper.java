package com.example.userapi.user;

import org.mapstruct.Mapper;

/** Entity to API representation. Compile-time generated; unmapped fields fail the build. */
@Mapper
public interface UserMapper {

  UserResponse toResponse(User user);
}
