// SPDX-FileCopyrightText: 2026 Digg - Agency for Digital Government
//
// SPDX-License-Identifier: EUPL-1.2

package se.digg.wallet.gateway.application.auth;

import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.web.DPoPAuthenticationEntryPoint;

/**
 * Authentication with a DPoP-bound access token from the authorization server, the token track that
 * replaces the challenge-response session. The token's {@code sub} is the account id and
 * {@code cnf.jkt} the thumbprint of the device key that must sign the DPoP proof of every request.
 */
public final class DpopTokenAuthentication {

  private DpopTokenAuthentication() {}

  /**
   * Accepts access tokens only with the DPoP scheme and a proof; a DPoP-bound token sent as a
   * bearer token is ignored, so the request is not authenticated. A request that is not
   * authenticated gets 401 with a DPoP challenge.
   */
  public static void configure(HttpSecurity http) {
    http.oauth2ResourceServer(resourceServer -> resourceServer
        .jwt(Customizer.withDefaults())
        .bearerTokenResolver(request -> null)
        .dPoP(Customizer.withDefaults())
        .authenticationEntryPoint(new DPoPAuthenticationEntryPoint()));
  }

  public static boolean isTokenAuthentication(Authentication authentication) {
    return authentication instanceof JwtAuthenticationToken token && token.isAuthenticated();
  }
}
