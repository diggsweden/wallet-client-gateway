// SPDX-FileCopyrightText: 2026 Digg - Agency for Digital Government
//
// SPDX-License-Identifier: EUPL-1.2

package se.digg.wallet.gateway.infrastructure.hsm.client;

import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;
import se.digg.wallet.gateway.client.hsm.v1.api.HandlersApi;
import se.digg.wallet.gateway.domain.exception.RemoteResourceNotFoundException;
import se.digg.wallet.gateway.domain.model.hsm.DeviceStateRegistration;
import se.digg.wallet.gateway.domain.model.hsm.DeviceStateRegistrationResult;
import se.digg.wallet.gateway.domain.model.hsm.HsmOperation;
import se.digg.wallet.gateway.domain.model.hsm.HsmOperationResult;
import se.digg.wallet.gateway.domain.ports.outbound.HsmPort;
import se.digg.wallet.gateway.infrastructure.hsm.mapper.HsmClientMapper;

@Component
public class HsmAdapter implements HsmPort {

  @Autowired
  private HandlersApi hsmApi;

  @Autowired
  private HsmClientMapper mapper;

  @Autowired
  private RetryTemplate hsmRetryTemplate;

  @Override
  public DeviceStateRegistrationResult registerState(DeviceStateRegistration request) {
    var clientRequest = mapper.toClientRequest(request);
    return hsmRetryTemplate.invoke(() -> {
      var result = hsmApi.createState(clientRequest);
      return mapper.toDomainResponse(result);
    });
  }

  @Override
  public HsmOperationResult submitAsync(HsmOperation request) {
    return hsmRetryTemplate.invoke(() -> {
      var result = hsmApi.service(mapper.toClientRequest(request));
      return mapper.toDomainResponse(result);
    });
  }

  @Override
  public HsmOperationResult getAsyncResult(UUID id) {
    try {
      return hsmRetryTemplate.invoke(() -> {
        var result = hsmApi.taskResponse(id);
        return mapper.toDomainResponse(result);
      });

    } catch (RestClientResponseException e) {
      if (HttpStatus.NOT_FOUND.value() == e.getStatusCode().value()) {
        throw new RemoteResourceNotFoundException(
            "HSM Request entry %s was not found in remote service.".formatted(id));
      } else {
        throw e;
      }
    }
  }
}
