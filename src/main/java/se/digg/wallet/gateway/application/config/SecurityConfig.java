// SPDX-FileCopyrightText: 2025 Digg - Agency for Digital Government
//
// SPDX-License-Identifier: EUPL-1.2

package se.digg.wallet.gateway.application.config;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderNotFoundException;
import org.springframework.security.authorization.AuthenticatedAuthorizationManager;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.RequestCacheConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.StringUtils;
import se.digg.wallet.gateway.application.auth.ChallengeResponseAuthentication;
import se.digg.wallet.gateway.application.auth.DpopTokenAuthentication;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

  private static final Logger logger = LoggerFactory.getLogger(SecurityConfig.class);
  public static final String API_KEY_HEADER = "X-API-KEY";
  // Set by Spring Boot once the management server has started on a port separate from the server
  private static final String LOCAL_MANAGEMENT_PORT = "local.management.port";

  private final byte[] apiSecret;
  private final byte[] oldApiSecret;
  private final List<String> publicPaths;
  private final List<String> apiKeyPaths;
  private final AntPathMatcher pathMatcher;

  public SecurityConfig(ApplicationConfig applicationConfig) {
    var apiSecret = applicationConfig.apisecret();
    if (!StringUtils.hasLength(apiSecret)) {
      logger.warn("apisecret is empty or not set, please check configuration settings");
    }

    this.apiSecret = toBytes(apiSecret);
    this.oldApiSecret = toBytes(applicationConfig.oldapisecret());
    this.publicPaths = applicationConfig.publicPaths();
    this.apiKeyPaths = applicationConfig.apiKeyPaths();
    this.pathMatcher = new AntPathMatcher();
  }

  private static byte[] toBytes(String secret) {
    return secret == null || secret.isBlank() ? null : secret.getBytes(StandardCharsets.UTF_8);
  }

  /** Permits all requests on the internal management port. */
  @Bean
  @Order(Ordered.HIGHEST_PRECEDENCE)
  public SecurityFilterChain managementSecurityFilterChain(HttpSecurity httpSecurity,
      Environment environment) {
    httpSecurity
        .securityMatcher(request -> isManagementPort(request, environment))
        .csrf(AbstractHttpConfigurer::disable)
        .requestCache(RequestCacheConfigurer::disable)
        .authorizeHttpRequests((authorize) -> authorize.anyRequest().permitAll());

    return httpSecurity.build();
  }

  static boolean isManagementPort(HttpServletRequest request, Environment environment) {
    var managementPort = environment.getProperty(LOCAL_MANAGEMENT_PORT, Integer.class);
    return managementPort != null && managementPort == request.getLocalPort();
  }

  /** The session track: the challenge-response session and the API key. */
  @Bean
  public SecurityFilterChain defaultSecurityFilterChain(HttpSecurity httpSecurity) {
    httpSecurity
        .csrf(AbstractHttpConfigurer::disable)
        // Unused by this stateless API (no redirect-based login flow); disabling it avoids
        // per-request session mishits against Valkey.
        .requestCache(RequestCacheConfigurer::disable)
        .authorizeHttpRequests((authorize) -> authorize
            .anyRequest()
            .access(gatewayAuthorizationMgr()));

    return httpSecurity.build();
  }

  /**
   * The token track: requests with an Authorization header, outside the public and API-key-only
   * paths, authenticate with a DPoP-bound access token and the API key only, without a session.
   * Enabled when the authorization server's JWKS is configured
   * (spring.security.oauth2.resourceserver.jwt.jwk-set-uri); otherwise it matches no request.
   */
  @Bean
  @Order(Ordered.HIGHEST_PRECEDENCE + 1)
  public SecurityFilterChain tokenSecurityFilterChain(HttpSecurity httpSecurity,
      ObjectProvider<JwtDecoder> jwtDecoder) {
    boolean enabled = jwtDecoder.getIfAvailable() != null;
    httpSecurity
        .securityMatcher(request -> enabled && isTokenRequest(request))
        .csrf(AbstractHttpConfigurer::disable)
        .requestCache(RequestCacheConfigurer::disable)
        // Never reads or creates a session, also when the request carries one
        .sessionManagement(session -> session
            .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests((authorize) -> authorize
            .anyRequest()
            .access((authentication, context) -> new AuthorizationDecision(
                DpopTokenAuthentication.isTokenAuthentication(authentication.get())
                    && hasValidApiKey(context.getRequest()))));

    if (enabled) {
      DpopTokenAuthentication.configure(httpSecurity);
    }

    return httpSecurity.build();
  }

  boolean isTokenRequest(HttpServletRequest request) {
    return request.getHeader(HttpHeaders.AUTHORIZATION) != null
        && !isPublicPath(request)
        && !isApiKeyPath(request);
  }

  // Disables auto config of user repository. Also the parent that the token chain's ProviderManager
  // calls when its providers fail (e.g. an expired token). It authenticates nothing; a parent's
  // ProviderNotFoundException is ignored, so the token error is kept. Returning
  // AuthenticationConfiguration's manager here made the parent call itself.
  // https://docs.spring.io/spring-security/reference/servlet/authentication/architecture.html#servlet-authentication-providermanager
  @Bean
  AuthenticationManager authenticationManager() {
    return authentication -> {
      throw new ProviderNotFoundException("No global authentication provider");
    };
  }

  /**
   * Same as normal "authenticated" except it also checks that it's a valid
   * ChallengeResponseAuthentication.
   */
  AuthorizationManager<RequestAuthorizationContext> challengeResponseAuthorizationMgr() {
    var defaultAuthenticationManager = AuthenticatedAuthorizationManager.authenticated();
    return (authentication, context) -> new AuthorizationDecision(
        checkIfGranted(defaultAuthenticationManager.authorize(authentication, context))
            && authentication.get() instanceof ChallengeResponseAuthentication);
  }

  private AuthorizationManager<RequestAuthorizationContext> gatewayAuthorizationMgr() {
    var challengeResponseMgr = challengeResponseAuthorizationMgr();
    return (authentication, context) -> {
      var request = context.getRequest();
      if (isPublicPath(request)) {
        return new AuthorizationDecision(true);
      }

      boolean apiKeyGranted = hasValidApiKey(request);
      if (isApiKeyPath(request)) {
        return new AuthorizationDecision(apiKeyGranted);
      }

      boolean authGranted = checkIfGranted(challengeResponseMgr.authorize(authentication, context));
      return new AuthorizationDecision(apiKeyGranted && authGranted);
    };
  }

  boolean hasValidApiKey(HttpServletRequest request) {
    var header = request.getHeader(API_KEY_HEADER);
    if (header == null) {
      return false;
    }
    return constantTimeEquals(apiSecret, header) || constantTimeEquals(oldApiSecret, header);
  }

  private boolean constantTimeEquals(byte[] secret, String header) {
    if (secret == null) {
      return false;
    }
    return MessageDigest.isEqual(secret, header.getBytes(StandardCharsets.UTF_8));
  }

  boolean isPublicPath(HttpServletRequest request) {
    return matchesAny(publicPaths, request);
  }

  boolean isApiKeyPath(HttpServletRequest request) {
    return matchesAny(apiKeyPaths, request);
  }

  private boolean matchesAny(List<String> patterns, HttpServletRequest request) {
    var path = request.getServletPath();
    return patterns.stream().anyMatch(pattern -> pathMatcher.match(pattern, path));
  }

  private boolean checkIfGranted(AuthorizationResult authorizationResult) {
    return authorizationResult != null && authorizationResult.isGranted();
  }
}
