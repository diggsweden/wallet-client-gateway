// SPDX-FileCopyrightText: 2026 Digg - Agency for Digital Government
//
// SPDX-License-Identifier: EUPL-1.2

package se.digg.wallet.gateway.application.auth;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * Counts validated challenge responses by API version and outcome: {@code success} when a session
 * is created, {@code failure} when the signed challenge is rejected. Each API version has its own
 * {@code version} tag, so v0 and v1 traffic can be told apart. All series are registered at startup
 * so they exist before the first login.
 */
@Component
public class ChallengeResponseAuthenticationMetrics {

  static final String NAME = "gateway.auth.challenge_response";

  private final Counter success;
  private final Counter failure;
  private final Counter successV1;
  private final Counter failureV1;

  public ChallengeResponseAuthenticationMetrics(MeterRegistry registry) {
    this.success = counter(registry, "v0", "success");
    this.failure = counter(registry, "v0", "failure");
    this.successV1 = counter(registry, "v1", "success");
    this.failureV1 = counter(registry, "v1", "failure");
  }

  private static Counter counter(MeterRegistry registry, String version, String outcome) {
    return Counter.builder(NAME)
        .description("Validated challenge-response authentication attempts")
        .tag("version", version)
        .tag("outcome", outcome)
        .register(registry);
  }

  public void recordSuccess() {
    success.increment();
  }

  public void recordFailure() {
    failure.increment();
  }

  public void recordSuccessV1() {
    successV1.increment();
  }

  public void recordFailureV1() {
    failureV1.increment();
  }
}
