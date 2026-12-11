// SPDX-FileCopyrightText: 2025 Digg - Agency for Digital Government
//
// SPDX-License-Identifier: EUPL-1.2

package se.digg.wallet.gateway.application.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "properties")
@Validated
public record ApplicationConfig(
    @NotBlank String apisecret,
    String oldapisecret,
    @NotEmpty List<String> publicPaths,
    @NotEmpty List<String> apiKeyPaths,
    @NotNull Walletprovider walletprovider,
    @NotNull Walletaccount walletaccount,
    @NotNull ChallengeCache challengeCache,
    @NotNull AuthChallenge authChallenge,
    @NotNull WalletR2ps walletR2ps,
    @NotNull FeatureFlags featureFlags,
    @NotNull ClientConfig clientConfig,
    @NotNull Maintenance maintenance,
    List<LoteProviderItem> loteProviders) {

  public ApplicationConfig {
    publicPaths = List.copyOf(publicPaths);
    apiKeyPaths = List.copyOf(apiKeyPaths);
    loteProviders = loteProviders != null ? List.copyOf(loteProviders) : null;
  }

  public record Walletprovider(@NotBlank String baseurl, @NotBlank String wuaPath) {
  }

  public record Walletaccount(@NotBlank String baseurl, @NotBlank Paths paths) {
    public record Paths(@NotBlank String post, @NotBlank String get) {
    }
  }

  public record WalletR2ps(@NotBlank String baseurl, @NotBlank Paths paths) {
    public record Paths(
        @NotBlank String syncOperation,
        @NotBlank String asyncRequest,
        @NotBlank String asyncPoll,
        @NotBlank String newState) {

    }
  }

  public record ChallengeCache(@NotBlank int ttlSeconds) {
  }

  /**
   * @param audience expected {@code aud} of the signed challenge JWT, the gateway's public URL
   */
  public record AuthChallenge(@NotBlank String audience) {
  }

  public record FeatureFlags(@NotBlank String filePath) {
  }

  /**
   * @param cacheMaxAge how long clients may cache the client config response
   * @param features feature names exposed to clients, evaluated from flags named
   *        {@code client.feature.<name>}. Flags not listed here are never returned.
   */
  public record ClientConfig(@NotNull Duration cacheMaxAge, List<String> features) {
    public ClientConfig {
      features = features == null ? List.of() : List.copyOf(features);
    }
  }

  /**
   * @param allowedPaths paths still served during a maintenance window, so clients can read the
   *        window from the client config
   */
  public record Maintenance(@NotEmpty List<String> allowedPaths) {
    public Maintenance {
      allowedPaths = List.copyOf(allowedPaths);
    }
  }

  public record LoteProviderItem(String id, URI url) {
  }
}
