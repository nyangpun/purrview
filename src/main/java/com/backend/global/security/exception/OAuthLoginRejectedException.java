package com.backend.global.security.exception;

import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;

public class OAuthLoginRejectedException extends OAuth2AuthenticationException {
  public OAuthLoginRejectedException(String message) {
    super(new OAuth2Error("login_rejected"), message);
  }
}
