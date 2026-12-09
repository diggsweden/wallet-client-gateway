// SPDX-FileCopyrightText: 2026 Digg - Agency for Digital Government
//
// SPDX-License-Identifier: EUPL-1.2

package se.digg.wallet.gateway.domain.service;

import com.nimbusds.jose.Algorithm;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.util.Base64URL;
import com.nimbusds.jwt.SignedJWT;
import java.text.ParseException;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientResponseException;
import se.digg.wallet.gateway.application.config.LogKey;
import se.digg.wallet.gateway.domain.model.account.Account;
import se.digg.wallet.gateway.domain.model.auth.AuthChallengeDto;
import se.digg.wallet.gateway.domain.model.auth.ValidateAuthChallengeRequestDto;
import se.digg.wallet.gateway.domain.model.common.Jwk;
import se.digg.wallet.gateway.infrastructure.account.WalletAccountAdapter;
import se.digg.wallet.gateway.infrastructure.auth.cache.ChallengeCache;
import se.digg.wallet.gateway.infrastructure.auth.model.AuthChallengeCacheValue;

@Service
public class AuthService {
  private final Logger logger = LoggerFactory.getLogger(AuthService.class);

  private final ChallengeCache challengeCache;
  private final WalletAccountAdapter walletAccountAdapter;

  public AuthService(ChallengeCache challengeCache, WalletAccountAdapter walletAccountAdapter) {
    this.challengeCache = challengeCache;
    this.walletAccountAdapter = walletAccountAdapter;
  }

  public AuthChallengeDto initChallenge(String accountId, String keyId) {
    var ecKey = getPublicEcKey(accountId, keyId);

    if (ecKey.isEmpty()) {
      logger.atLevel(Level.WARN)
          .addKeyValue(LogKey.ACCOUNT_ID.getValue(), accountId)
          .addKeyValue(LogKey.DEVICE_KEY_ID.getValue(), keyId)
          .log("Initialize Auth Challenge failed, accountId={}, keyId={}", accountId, keyId);

      // generate nonce but do not cache it
      // rate limit this case harshly
      return new AuthChallengeDto(AuthChallengeCacheValue.generateNonce());
    }

    logger.atLevel(Level.DEBUG)
        .addKeyValue(LogKey.ACCOUNT_ID.getValue(), accountId)
        .addKeyValue(LogKey.DEVICE_KEY_ID.getValue(), keyId)
        .log("Initialize Auth Challenge, accountId={}, keyId={}", accountId, keyId);

    var challenge = AuthChallengeCacheValue.generate(accountId, ecKey.get());
    challengeCache.store(challenge);

    return new AuthChallengeDto(challenge.nonce());
  }

  public Optional<ValidationResult> validateChallenge(
      ValidateAuthChallengeRequestDto validateAuthChallengeRequestDto) {
    try {
      SignedJWT signedJwt = SignedJWT.parse(validateAuthChallengeRequestDto.signedJwt());
      String nonce = signedJwt.getJWTClaimsSet().getClaimAsString("nonce");

      var challengeValue = challengeCache.get(nonce);
      if (challengeValue.isEmpty()) {
        logger.warn("Validate Auth Challenge failed. Invalid nonce={}", nonce);
        return Optional.empty();
      }

      var accountId = challengeValue.get().accountId();
      var ecPublicJwk = JWK.parse(challengeValue.get().publicKey()).toECKey();

      if (!signedJwt.getHeader().getKeyID().equals(ecPublicJwk.getKeyID())) {
        logger.atLevel(Level.INFO)
            .addKeyValue(LogKey.ACCOUNT_ID.getValue(), accountId)
            .log("Validate Auth Challenge failed. KeyID miss match. AccountId={}", accountId);
        return Optional.empty();
      }
      JWSVerifier verifier = new ECDSAVerifier(ecPublicJwk);

      if (signedJwt.verify(verifier)) {
        logger.atLevel(Level.DEBUG)
            .addKeyValue(LogKey.ACCOUNT_ID.getValue(), accountId)
            .log("Auth Challenge validation success. AccountId={}", accountId);
        return Optional.of(new ValidationResult(accountId));
      } else {
        logger.atLevel(Level.INFO)
            .addKeyValue(LogKey.ACCOUNT_ID.getValue(), accountId)
            .log("Auth Challenge validation failed. AccountId={}", accountId);
        return Optional.empty();
      }
    } catch (ParseException parseException) {
      logger.warn("Auth Challenge failure. Unable to parse claimset of signed JWT. {}",
          parseException.getMessage(), parseException);
      return Optional.empty();
    } catch (JOSEException joseException) {
      logger.warn("Auth Challenge key encryption failure. {}", joseException.getMessage(),
          joseException);
      return Optional.empty();
    }
  }

  private Optional<ECKey> getPublicEcKey(String accountId, String keyId) {
    if (accountId == null) {
      logger.info("Unable to handle Auth Challenge. AccountId is empty.");
      return Optional.empty();
    }

    Account account;
    try {
      final UUID accountUuid = UUID.fromString(accountId);
      account = walletAccountAdapter.getAccount(accountUuid);

    } catch (IllegalArgumentException e) {
      logger.info("No account present for accountId={}. Not a valid UUID.", accountId, e);
      return Optional.empty();

    } catch (RestClientResponseException e) {
      if (HttpStatus.NOT_FOUND == e.getStatusCode()) {
        logger.atLevel(Level.INFO)
            .addKeyValue(LogKey.ACCOUNT_ID.getValue(), accountId)
            .log("No account present for accountId={}.", accountId);
        return Optional.empty();
      } else {
        throw e;
      }
    }

    try {
      Jwk publicKey = account.deviceKey();

      if (!keyId.equals(publicKey.kid())) {
        logger.atLevel(Level.INFO)
            .addKeyValue(LogKey.ACCOUNT_ID.getValue(), accountId)
            .log("Device keyId={} miss match, accountId={}", keyId, accountId);
        return Optional.empty();
      }
      ECKey publicEcKey = new ECKey.Builder(
          Curve.parse(publicKey.crv()),
          Base64URL.from(publicKey.x()),
          Base64URL.from(publicKey.y()))
          .algorithm(Algorithm.parse(publicKey.alg()))
          .keyID(publicKey.kid())
          .keyUse(KeyUse.parse(publicKey.use()))
          .build();
      return Optional.of(publicEcKey.toPublicJWK());

    } catch (ParseException parseException) {
      logger.info("Unable to parse claimset of signed JWT. {}",
          parseException.getMessage(), parseException);
      return Optional.empty();
    }
  }

  public record ValidationResult(String accountId) {
  }

}
