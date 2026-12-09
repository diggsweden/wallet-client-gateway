// SPDX-FileCopyrightText: 2026 Digg - Agency for Digital Government
//
// SPDX-License-Identifier: EUPL-1.2

package se.digg.wallet.gateway.domain.service;

import jakarta.annotation.Nullable;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import se.digg.wallet.gateway.domain.model.attestation.KeyAttestation;
import se.digg.wallet.gateway.domain.model.attestation.WalletInstanceAttestation;
import se.digg.wallet.gateway.domain.model.common.Jwk;
import se.digg.wallet.gateway.domain.ports.outbound.AttestationIssuerPort;

@Service
public class AttestationService {

  private final Logger logger = LoggerFactory.getLogger(AttestationService.class);

  @Autowired
  private AttestationIssuerPort attestationIssuerPort;

  public KeyAttestation createKeyAttestation(List<Jwk> keys, @Nullable String nonce) {

    var keyAttestation = attestationIssuerPort.createKeyAttestation(keys, nonce);
    logger.info("Create KeyAttestation");

    return keyAttestation;
  }

  public WalletInstanceAttestation createWalletInstanceAttestation(Jwk key) {

    var walletInstanceAttestation = attestationIssuerPort.createWalletInstanceAttestation(key);
    logger.info("Create WalletInstanceAttestation");

    return walletInstanceAttestation;
  }
}
