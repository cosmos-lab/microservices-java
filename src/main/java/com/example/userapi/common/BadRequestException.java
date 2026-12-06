package com.example.userapi.common;

/** Maps to HTTP 400 for business-rule violations that bean validation cannot express. */
public class BadRequestException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public BadRequestException(String message) {
    super(message);
  }
}
