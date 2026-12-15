// SPDX-FileCopyrightText: 2026 Digg - Agency for Digital Government
//
// SPDX-License-Identifier: EUPL-1.2

package se.digg.wallet.gateway.application.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static se.digg.wallet.gateway.application.controller.util.DpopTokens.accessToken;
import static se.digg.wallet.gateway.application.controller.util.DpopTokens.newKey;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.nimbusds.jose.jwk.ECKey;
import com.redis.testcontainers.RedisContainer;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.wiremock.spring.InjectWireMock;
import se.digg.wallet.gateway.api.v0.model.EcJwkRequest;
import se.digg.wallet.gateway.api.v0.model.RegisterStateRequest;
import se.digg.wallet.gateway.application.config.SecurityConfig;
import se.digg.wallet.gateway.application.controller.util.AuthorizationServerMock;
import se.digg.wallet.gateway.application.controller.util.DpopTokens;
import se.digg.wallet.gateway.application.controller.util.RedisTestConfiguration;
import se.digg.wallet.gateway.domain.model.hsm.DeviceStateRegistrationResultBuilder;
import se.digg.wallet.gateway.domain.model.hsm.EcPublicJwkBuilder;
import se.digg.wallet.gateway.domain.service.HsmService;

/**
 * With a DPoP-bound access token, the device state is only saved for the key the token is bound to.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri="
            + "http://localhost:${wiremock.authorization-server.port}/oauth2/jwks",
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=" + DpopTokens.ISSUER,
        "spring.security.oauth2.resourceserver.jwt.audiences=" + DpopTokens.AUDIENCE,
        "spring.security.oauth2.resourceserver.jwt.jws-algorithms=ES256"})
@AuthorizationServerMock
@Testcontainers
@ActiveProfiles("test")
class DeviceStateTokenComponentIT {

  private static final String PATH = "/hsm/v0/device-states";
  private static final String API_KEY = "my_secret_key";
  private static final ECKey SIGNING_KEY = newKey("as-key");

  @Container
  @ServiceConnection
  static RedisContainer redisContainer = RedisTestConfiguration.redisContainer();

  @LocalServerPort
  private int port;

  @InjectWireMock(AuthorizationServerMock.NAME)
  private WireMockServer authorizationServer;

  @MockitoBean
  private HsmService hsmService;

  private RestTestClient client;
  private final String accountId = UUID.randomUUID().toString();
  private final ECKey deviceKey = newKey(UUID.randomUUID().toString());

  @BeforeEach
  void setUp() {
    DpopTokens.stubJwks(authorizationServer, SIGNING_KEY);
    client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
  }

  @Test
  void the_state_of_the_bound_key_is_saved_under_the_account_in_the_token() {
    when(hsmService.registerState(any(), eq(accountId))).thenReturn(
        DeviceStateRegistrationResultBuilder.builder()
            .status("OK")
            .serverJwsPublicKey(EcPublicJwkBuilder.builder()
                .kty("EC").crv("P-256").x("x").y("y").kid("server-key").build())
            .build());

    saveState(deviceKey).expectStatus().isCreated();

    verify(hsmService).registerState(any(), eq(accountId));
  }

  @Test
  void a_device_key_other_than_the_bound_key_is_a_bad_request() {
    saveState(newKey("other-key")).expectStatus().isBadRequest();

    verifyNoInteractions(hsmService);
  }

  private RestTestClient.ResponseSpec saveState(ECKey key) {
    String token = accessToken(SIGNING_KEY, accountId, deviceKey);
    return client.post().uri(PATH)
        .header("Authorization", "DPoP " + token)
        .header("DPoP",
            DpopTokens.proof(deviceKey, "POST", "http://localhost:" + port + PATH, token))
        .header(SecurityConfig.API_KEY_HEADER, API_KEY)
        .body(RegisterStateRequest.builder()
            .deviceKey(EcJwkRequest.builder()
                .kty("EC")
                .crv("P-256")
                .kid(key.getKeyID())
                .x(key.getX().toString())
                .y(key.getY().toString())
                .build())
            .build())
        .exchange();
  }
}
