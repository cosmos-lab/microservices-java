package com.example.userapi.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;

/** 403 for authenticated callers that lack permission. */
public class RestAccessDeniedHandler implements AccessDeniedHandler {

  private final ObjectMapper mapper;

  public RestAccessDeniedHandler(ObjectMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public void handle(
      HttpServletRequest request, HttpServletResponse response, AccessDeniedException accessDeniedException)
      throws IOException {
    ProblemResponses.write(mapper, response, HttpStatus.FORBIDDEN, "You do not have permission to perform this action");
  }
}
