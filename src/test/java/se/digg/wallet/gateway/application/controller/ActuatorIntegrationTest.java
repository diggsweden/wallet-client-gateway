// SPDX-FileCopyrightText: 2025 Digg - Agency for Digital Government
//
// SPDX-License-Identifier: EUPL-1.2

package se.digg.wallet.gateway.application.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.redis.testcontainers.RedisContainer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import se.digg.wallet.gateway.application.controller.util.RedisTestConfiguration;


@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@ActiveProfiles("test")
@AutoConfigureRestTestClient
class ActuatorIntegrationTest {


  @Container
  @ServiceConnection
  static RedisContainer redisContainer = RedisTestConfiguration.redisContainer();

  @Autowired
  private RestTestClient restClient;

  @LocalServerPort
  private int serverPort;

  @LocalManagementPort
  private int managementPort;

  @Test
  void managementPortIsSeparateFromServerPort() {
    assertThat(managementPort).isNotEqualTo(serverPort);
  }

  @Test
  void healthIsServedWithoutAuthenticationOnManagementPort() {
    var response = managementClient().get()
        .uri("/actuator/health")
        .exchange();

    response.expectStatus().isOk();
  }

  @Test
  void prometheusIsServedWithoutAuthenticationOnManagementPort() {
    var response = managementClient().get()
        .uri("/actuator/prometheus")
        .exchange();

    response.expectStatus().isOk();
  }

  @Test
  void actuatorIsNotPublicOnServerPort() {
    var response = restClient.get()
        .uri("/actuator/health")
        .exchange();

    response.expectStatus().value(status -> assertThat(status).isIn(401, 403, 404));
  }

  private RestTestClient managementClient() {
    return RestTestClient.bindToServer()
        .baseUrl("http://localhost:" + managementPort)
        .build();
  }

}
