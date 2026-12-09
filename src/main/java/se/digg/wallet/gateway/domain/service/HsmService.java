// SPDX-FileCopyrightText: 2025 Digg - Agency for Digital Government
//
// SPDX-License-Identifier: EUPL-1.2

package se.digg.wallet.gateway.domain.service;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.stereotype.Service;
import se.digg.wallet.gateway.application.config.LogKey;
import se.digg.wallet.gateway.domain.model.account.SecurityEnvelope;
import se.digg.wallet.gateway.domain.model.account.SecurityEnvelopes;
import se.digg.wallet.gateway.domain.model.hsm.DeviceStateRegistration;
import se.digg.wallet.gateway.domain.model.hsm.DeviceStateRegistrationResult;
import se.digg.wallet.gateway.domain.model.hsm.HsmOperation;
import se.digg.wallet.gateway.domain.model.hsm.HsmOperationBuilder;
import se.digg.wallet.gateway.domain.model.hsm.HsmOperationResult;
import se.digg.wallet.gateway.domain.ports.outbound.HsmPort;

@Service
public class HsmService {

  private final Logger logger = LoggerFactory.getLogger(HsmService.class);

  private final HsmPort hsmPort;
  private final AccountService accountService;

  HsmService(HsmPort hsmPort, AccountService accountService) {
    this.hsmPort = hsmPort;
    this.accountService = accountService;
  }

  public DeviceStateRegistrationResult registerState(DeviceStateRegistration request,
      String accountId) {

    logger.atLevel(Level.DEBUG)
        .addKeyValue(LogKey.ACCOUNT_ID.getValue(), accountId)
        .log("Register device state for account id={}", accountId);

    DeviceStateRegistrationResult result = hsmPort.registerState(request);

    var clientId = result.clientId();
    if (clientId != null) {
      accountService.saveHsmClientId(result.clientId(), accountId);
    } else {
      logger.debug("Result HSM ClientId is null. Account id={} not updated.", accountId);
    }

    persistStateJws(result.stateJws(), accountId);
    return result;
  }

  public HsmOperationResult submitAsync(HsmOperation request, String accountId) {

    logger.atLevel(Level.INFO)
        .addKeyValue(LogKey.ACCOUNT_ID.getValue(), accountId)
        .log("Submit HSM Request for account id={}", accountId);

    HsmOperationResult result = hsmPort.submitAsync(withAccountState(request, accountId));
    persistStateJws(result.stateJws(), accountId);
    return result;
  }

  public HsmOperationResult getAsyncResult(UUID id, String accountId) {

    logger.atLevel(Level.INFO)
        .addKeyValue(LogKey.ACCOUNT_ID.getValue(), accountId)
        .log("Find HSM Result id={} for account id={}", accountId);

    HsmOperationResult result = hsmPort.getAsyncResult(id);
    persistStateJws(result.stateJws(), accountId);
    return result;
  }

  private HsmOperation withAccountState(HsmOperation request, String accountId) {
    return HsmOperationBuilder.builder(request)
        .clientId(accountService.getHsmClientId(accountId))
        .stateJws(currentStateJws(accountId))
        .build();
  }

  private String currentStateJws(String accountId) {
    SecurityEnvelopes envelopes = accountService.getSecurityEnvelopes(accountId);
    if (envelopes == null || envelopes.items() == null || envelopes.items().isEmpty()) {
      return null;
    }
    return envelopes.items().getFirst().content();
  }

  private void persistStateJws(String stateJws, String accountId) {
    if (stateJws == null) {
      logger.atLevel(Level.DEBUG)
          .addKeyValue(LogKey.ACCOUNT_ID.getValue(), accountId)
          .log("HSM StateJws is null and not persisted to account id={}", accountId);
      return;
    }
    accountService.addAccountSecurityEnvelope(new SecurityEnvelope(stateJws), accountId);
  }
}
