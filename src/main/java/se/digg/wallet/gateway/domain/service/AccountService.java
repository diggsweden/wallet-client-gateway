// SPDX-FileCopyrightText: 2026 Digg - Agency for Digital Government
//
// SPDX-License-Identifier: EUPL-1.2

package se.digg.wallet.gateway.domain.service;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.stereotype.Service;
import se.digg.wallet.gateway.application.config.LogKey;
import se.digg.wallet.gateway.domain.model.account.Account;
import se.digg.wallet.gateway.domain.model.account.NewAccount;
import se.digg.wallet.gateway.domain.model.account.SecurityEnvelope;
import se.digg.wallet.gateway.domain.model.account.SecurityEnvelopes;
import se.digg.wallet.gateway.domain.model.account.WalletPut;
import se.digg.wallet.gateway.domain.model.common.Jwk;
import se.digg.wallet.gateway.domain.ports.outbound.AccountPort;

@Service
public class AccountService {

  private static final Logger logger = LoggerFactory.getLogger(AccountService.class);
  private final AccountPort accountPort;

  public AccountService(AccountPort accountPort) {
    this.accountPort = accountPort;
  }

  public Account createAccount(NewAccount request) {

    var account = accountPort.createAccount(request);
    logger.atLevel(Level.INFO)
        .addKeyValue(LogKey.ACCOUNT_ID.getValue(), account.id())
        .addKeyValue(LogKey.DEVICE_KEY_ID.getValue(), account.deviceKey().kid())
        .log("Create new account, accountId={}, device keyId={}", account.id(),
            account.deviceKey().kid());

    return account;
  }

  public WalletPut putWallet(UUID accountId, Jwk deviceKey) {

    logger.atLevel(Level.INFO)
        .addKeyValue(LogKey.ACCOUNT_ID.getValue(), accountId)
        .addKeyValue(LogKey.DEVICE_KEY_ID.getValue(), deviceKey.kid())
        .log("Put wallet, accountId={}, device keyId={}", accountId, deviceKey.kid());

    return accountPort.putWallet(accountId, deviceKey);
  }

  public void addAccountSecurityEnvelope(SecurityEnvelope securityEnvelope, String accountId) {

    accountPort.addSecurityEnvelope(securityEnvelope, accountId);

    logger.atLevel(Level.DEBUG)
        .addKeyValue(LogKey.ACCOUNT_ID.getValue(), accountId)
        .log("Add SecurityEnvelope, accountId={}", accountId);
  }

  public SecurityEnvelopes getSecurityEnvelopes(String accountId) {

    logger.atLevel(Level.DEBUG)
        .addKeyValue(LogKey.ACCOUNT_ID.getValue(), accountId)
        .log("Find HSM SecurityEnvelope, accountId={}", accountId);

    return accountPort.getSecurityEnvelopes(accountId);
  }

  public String getHsmClientId(String accountId) {

    logger.atLevel(Level.DEBUG)
        .addKeyValue(LogKey.ACCOUNT_ID.getValue(), accountId)
        .log("Find HSM ClientID, accountId={}", accountId);

    return accountPort.getHsmClientId(accountId);
  }

  public void saveHsmClientId(String clientId, String accountId) {

    accountPort.saveHsmClientId(clientId, accountId);

    logger.atLevel(Level.DEBUG)
        .addKeyValue(LogKey.ACCOUNT_ID.getValue(), accountId)
        .addKeyValue(LogKey.HSM_CLIENT_ID.getValue(), clientId)
        .log("Add HSM ClientID={}, accountId={}", clientId, accountId);
  }
}
