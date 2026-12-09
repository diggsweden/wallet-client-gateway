// SPDX-FileCopyrightText: 2026 Digg - Agency for Digital Government
//
// SPDX-License-Identifier: EUPL-1.2

package se.digg.wallet.gateway.application.config;

public enum LogKey {
  ACCOUNT_ID("wallet.account.id"),
  DEVICE_KEY_ID("wallet.device.kid"),
  HSM_CLIENT_ID("wallet.hsm.client.id");

  private final String value;

  LogKey(String key) {
    this.value = key;
  }

  public String getValue() {
    return value;
  }
}
