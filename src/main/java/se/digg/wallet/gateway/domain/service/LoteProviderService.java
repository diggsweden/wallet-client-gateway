// SPDX-FileCopyrightText: 2026 Digg - Agency for Digital Government
//
// SPDX-License-Identifier: EUPL-1.2

package se.digg.wallet.gateway.domain.service;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import se.digg.wallet.gateway.domain.model.lote.LoteProvider;
import se.digg.wallet.gateway.domain.ports.outbound.LoteProviderPort;

@Service
public class LoteProviderService {

  private static final Logger logger = LoggerFactory.getLogger(LoteProviderService.class);

  @Autowired
  private LoteProviderPort loteProviderPort;

  public List<LoteProvider> getLoteProviders() {
    logger.trace("Serve LoTE providers");
    return loteProviderPort.getLoteProviders();
  }
}
