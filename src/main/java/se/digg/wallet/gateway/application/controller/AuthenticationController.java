// SPDX-FileCopyrightText: 2025 Digg - Agency for Digital Government
//
// SPDX-License-Identifier: EUPL-1.2

package se.digg.wallet.gateway.application.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import se.digg.wallet.gateway.api.v0.AuthenticationApi;
import se.digg.wallet.gateway.api.v0.model.AuthChallengeRequest;
import se.digg.wallet.gateway.api.v0.model.AuthChallengeResponse;
import se.digg.wallet.gateway.api.v0.model.SessionResponse;
import se.digg.wallet.gateway.application.auth.ChallengeResponseAuthentication;
import se.digg.wallet.gateway.application.auth.ChallengeResponseAuthenticationMetrics;
import se.digg.wallet.gateway.domain.model.auth.ValidateAuthChallengeRequestDto;
import se.digg.wallet.gateway.domain.service.AuthService;

@RestController
public class AuthenticationController implements AuthenticationApi {

  private final AuthService authService;
  private final ChallengeResponseAuthenticationMetrics metrics;
  private final HttpServletRequest request;

  // request is a proxy to the current request, safe to inject into this singleton
  public AuthenticationController(AuthService authService,
      ChallengeResponseAuthenticationMetrics metrics, HttpServletRequest request) {
    this.authService = authService;
    this.metrics = metrics;
    this.request = request;
  }

  @Override
  public ResponseEntity<AuthChallengeResponse> initChallenge(String accountId, String keyId) {
    var challenge = authService.initChallenge(accountId, keyId);
    var response = AuthChallengeResponse.builder()
        .nonce(challenge.nonce())
        .build();
    return ResponseEntity.ok(response);
  }

  @Override
  public ResponseEntity<SessionResponse> validateChallenge(
      AuthChallengeRequest authChallengeRequest) {
    var challengeRequest = new ValidateAuthChallengeRequestDto(authChallengeRequest.getSignedJwt());
    var validationResult = authService.validateChallenge(challengeRequest);
    if (validationResult.isPresent()) {
      HttpServletRequest req =
          ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes()).getRequest();
      createAndSaveSession(req, validationResult.orElseThrow());
      metrics.recordSuccess();
      String sessionId = req.getSession(false).getId();
      var response = SessionResponse.builder()
          .sessionId(sessionId)
          .build();
      return ResponseEntity.ok(response);
    }
    metrics.recordFailure();
    return ResponseEntity.status(401).build();
  }

  @Override
  public ResponseEntity<SessionResponse> validateChallengeV1(
      AuthChallengeRequest authChallengeRequest) {
    var validationResult = authService.validateChallengeV1(authChallengeRequest.getSignedJwt());
    if (validationResult.isEmpty()) {
      metrics.recordFailureV1();
      return ResponseEntity.status(401).build();
    }

    createAndSaveSession(request, validationResult.get());
    metrics.recordSuccessV1();
    return ResponseEntity.ok(
        SessionResponse.builder().sessionId(request.getSession(false).getId()).build());
  }

  private void createAndSaveSession(
      HttpServletRequest req, AuthService.ValidationResult validationResult) {
    var session = req.getSession(true);
    // new id at every login, so a session id known before login is never authenticated
    req.changeSessionId();
    var auth = new ChallengeResponseAuthentication(validationResult.accountId());
    var context = SecurityContextHolder.getContext();
    context.setAuthentication(auth);
    session.setAttribute(
        HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
  }
}
