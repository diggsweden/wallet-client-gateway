// SPDX-FileCopyrightText: 2026 Digg - Agency for Digital Government
//
// SPDX-License-Identifier: EUPL-1.2

package se.digg.wallet.gateway.domain.service;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static se.digg.wallet.gateway.domain.service.AuthService.CHALLENGE_JWT_TYPE;

import com.nimbusds.jose.Algorithm;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.RestClientResponseException;
import se.digg.wallet.gateway.application.config.ApplicationConfig;
import se.digg.wallet.gateway.application.model.AccountTestBuilder;
import se.digg.wallet.gateway.domain.model.auth.ValidateAuthChallengeRequestDto;
import se.digg.wallet.gateway.domain.service.AuthService.ValidationResult;
import se.digg.wallet.gateway.infrastructure.account.WalletAccountAdapter;
import se.digg.wallet.gateway.infrastructure.auth.cache.ChallengeCache;
import se.digg.wallet.gateway.infrastructure.auth.model.AuthChallengeCacheValue;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

  private static final String ACCOUNT_ID = "61128b3c-ef55-4410-8dff-d8e8bf0cb9a7";
  private static final String AUDIENCE = "https://client-gateway.test";

  @Mock
  ChallengeCache challengeCache;

  @Mock
  WalletAccountAdapter walletAccountAdapter;

  AuthService authService;

  @BeforeEach
  void setUp() {
    var config = new ApplicationConfig(null, null, List.of(), List.of(), null, null,
        new ApplicationConfig.ChallengeCache(30), new ApplicationConfig.AuthChallenge(AUDIENCE),
        null, null, null, null, null);
    authService = new AuthService(challengeCache, walletAccountAdapter, config);
  }

  @Test
  void validInputResultsInCachedValue() throws Exception {
    var keyId = "kid";
    var ecJwk = new ECKeyGenerator(Curve.P_256)
        .keyID(keyId)
        .algorithm(Algorithm.NONE)
        .keyUse(KeyUse.SIGNATURE)
        .generate();

    var account = AccountTestBuilder.generateAccount(ecJwk).build();

    when(walletAccountAdapter.getAccount(any())).thenReturn(account);

    var challenge = authService.initChallenge(ACCOUNT_ID, keyId);

    assertThat(challenge).isNotNull();
    verify(challengeCache).store(any());
  }

  @Test
  void accountNotFoundResultsInNothingCached() {
    var keyId = "kid";

    var restClientResponseException = new RestClientResponseException(
        "Requested resource not found",
        404,
        "Not Found",
        null, null, null);
    when(walletAccountAdapter.getAccount(any())).thenThrow(restClientResponseException);

    var challenge = authService.initChallenge(ACCOUNT_ID, keyId);

    assertThat(challenge).isNotNull();
    verify(challengeCache, never()).store(any());
  }

  @Test
  void kidNotFoundResultsInNothingCached() throws Exception {
    var keyId = "kid";
    var ecJwk = new ECKeyGenerator(Curve.P_256)
        .keyID(keyId)
        .algorithm(Algorithm.NONE)
        .keyUse(KeyUse.SIGNATURE)
        .generate();

    var account = AccountTestBuilder.generateAccount(ecJwk).build();

    when(walletAccountAdapter.getAccount(any())).thenReturn(account);

    var challenge = authService.initChallenge(ACCOUNT_ID, "WRONG_KID");

    assertThat(challenge).isNotNull();
    verify(challengeCache, never()).store(any());
  }

  @Test
  void testValidateChallenge() throws JOSEException {
    ECKey ecJwk = new ECKeyGenerator(Curve.P_256)
        .keyID("123")
        .algorithm(Algorithm.NONE)
        .keyUse(KeyUse.SIGNATURE)
        .generate();
    String nonce = AuthChallengeCacheValue.generate(ACCOUNT_ID, ecJwk).nonce();

    when(challengeCache.get(nonce))
        .thenReturn(Optional.of(fromNonce(nonce, ecJwk)));

    String signedJwt = createSignedJwt(ecJwk, nonce);
    ValidateAuthChallengeRequestDto authChallangeResonse =
        new ValidateAuthChallengeRequestDto(signedJwt);
    assertThat(authService.validateChallenge(authChallangeResonse)).isPresent();
  }

  @Test
  void testInvalidNonce() throws JOSEException {
    ECKey ecJwk = new ECKeyGenerator(Curve.P_256)
        .keyID("123")
        .algorithm(Algorithm.NONE)
        .keyUse(KeyUse.SIGNATURE)
        .generate();
    String nonce = AuthChallengeCacheValue.generate(ACCOUNT_ID, ecJwk).nonce();
    when(challengeCache.get(nonce)).thenReturn(Optional.empty());
    String signedJwt = createSignedJwt(ecJwk, nonce);
    ValidateAuthChallengeRequestDto authChallangeResonse =
        new ValidateAuthChallengeRequestDto(signedJwt);
    assertThat(authService.validateChallenge(authChallangeResonse)).isNotPresent();
  }

  @Test
  void testWrongKid() throws Exception {
    ECKey ecJwk = new ECKeyGenerator(Curve.P_256)
        .keyID("CORRET")
        .algorithm(Algorithm.NONE)
        .keyUse(KeyUse.SIGNATURE)
        .generate();
    String nonce = AuthChallengeCacheValue.generate(ACCOUNT_ID, ecJwk).nonce();

    var ecPublicJwkMap = ecJwk.toPublicJWK().toJSONObject();
    ecPublicJwkMap.put("kid", "WRONG");
    var ecPublicJwk = ECKey.parse(ecPublicJwkMap);

    when(challengeCache.get(nonce))
        .thenReturn(Optional.of(fromNonce(nonce, ecPublicJwk)));

    String signedJwt = createSignedJwt(ecJwk, nonce);
    ValidateAuthChallengeRequestDto authChallangeResonse =
        new ValidateAuthChallengeRequestDto(signedJwt);
    assertThat(authService.validateChallenge(authChallangeResonse)).isNotPresent();
  }

  @Test
  void challengeJwtWithoutKidIsRejected() throws JOSEException {
    ECKey ecJwk = new ECKeyGenerator(Curve.P_256)
        .keyID("123")
        .algorithm(Algorithm.NONE)
        .keyUse(KeyUse.SIGNATURE)
        .generate();
    String nonce = AuthChallengeCacheValue.generate(ACCOUNT_ID, ecJwk).nonce();

    when(challengeCache.get(nonce))
        .thenReturn(Optional.of(fromNonce(nonce, ecJwk)));

    var header = new JWSHeader.Builder(JWSAlgorithm.ES256).type(CHALLENGE_JWT_TYPE).build();

    assertThat(validateV0(sign(ecJwk, header, validClaims(nonce).build()))).isEmpty();
  }

  @Test
  void v0AcceptsChallengeJwtWithoutTypAndClaims() throws JOSEException {
    ECKey ecJwk = generateKey();
    String nonce = cachedNonce(ecJwk);
    var header = new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(ecJwk.getKeyID()).build();
    var claims = new JWTClaimsSet.Builder().claim("nonce", nonce).build();

    assertThat(validateV0(sign(ecJwk, header, claims))).isPresent();
  }

  @Test
  void v1AcceptsChallengeJwtWithTypAndClaims() throws JOSEException {
    ECKey ecJwk = generateKey();
    String nonce = cachedNonce(ecJwk);

    assertThat(validateV1(createSignedJwt(ecJwk, nonce)))
        .contains(new ValidationResult(ACCOUNT_ID));
  }

  @Test
  void challengeJwtWithWrongTypIsRejected() throws JOSEException {
    ECKey ecJwk = generateKey();
    String nonce = cachedNonce(ecJwk);
    var header = validHeader(ecJwk).type(new JOSEObjectType("dpop+jwt")).build();

    assertThat(validateV1(sign(ecJwk, header, validClaims(nonce).build()))).isEmpty();
  }

  @Test
  void challengeJwtWithoutTypIsRejected() throws JOSEException {
    ECKey ecJwk = generateKey();
    String nonce = cachedNonce(ecJwk);
    var header = new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(ecJwk.getKeyID()).build();

    assertThat(validateV1(sign(ecJwk, header, validClaims(nonce).build()))).isEmpty();
  }

  @Test
  void challengeJwtForAnotherAudienceIsRejected() throws JOSEException {
    ECKey ecJwk = generateKey();
    String nonce = cachedNonce(ecJwk);
    var claims = validClaims(nonce).audience("https://other-service.test").build();

    assertThat(validateV1(sign(ecJwk, validHeader(ecJwk).build(), claims))).isEmpty();
  }

  @Test
  void challengeJwtForAnotherAccountIsRejected() throws JOSEException {
    ECKey ecJwk = generateKey();
    String nonce = cachedNonce(ecJwk);
    var claims = validClaims(nonce).subject("another-account").build();

    assertThat(validateV1(sign(ecJwk, validHeader(ecJwk).build(), claims))).isEmpty();
  }

  @Test
  void challengeJwtWithoutIssueTimeIsRejected() throws JOSEException {
    ECKey ecJwk = generateKey();
    String nonce = cachedNonce(ecJwk);
    var claims = validClaims(nonce).issueTime(null).build();

    assertThat(validateV1(sign(ecJwk, validHeader(ecJwk).build(), claims))).isEmpty();
  }

  @Test
  void challengeJwtIssuedLongerAgoThanTheChallengeTtlIsRejected() throws JOSEException {
    ECKey ecJwk = generateKey();
    String nonce = cachedNonce(ecJwk);
    var claims = validClaims(nonce)
        .issueTime(Date.from(Instant.now().minusSeconds(30 + 30 + 5)))
        .build();

    assertThat(validateV1(sign(ecJwk, validHeader(ecJwk).build(), claims))).isEmpty();
  }

  @Test
  void challengeJwtIssuedInTheFutureIsRejected() throws JOSEException {
    ECKey ecJwk = generateKey();
    String nonce = cachedNonce(ecJwk);
    var claims = validClaims(nonce)
        .issueTime(Date.from(Instant.now().plusSeconds(30 + 5)))
        .build();

    assertThat(validateV1(sign(ecJwk, validHeader(ecJwk).build(), claims))).isEmpty();
  }

  @Test
  void testBadSignature() throws JOSEException {
    ECKey ecJwk = new ECKeyGenerator(Curve.P_256)
        .keyID("123")
        .algorithm(Algorithm.NONE)
        .keyUse(KeyUse.SIGNATURE)
        .generate();
    String nonce = AuthChallengeCacheValue.generate(ACCOUNT_ID, ecJwk).nonce();

    when(challengeCache.get(nonce))
        .thenReturn(Optional.of(fromNonce(nonce, ecJwk)));

    String signedJwt = createSignedJwt(ecJwk, nonce) + "bad";
    ValidateAuthChallengeRequestDto authChallangeResonse =
        new ValidateAuthChallengeRequestDto(signedJwt);
    assertThat(authService.validateChallenge(authChallangeResonse)).isEmpty();
  }

  private String createSignedJwt(ECKey ecJwk, String nonce) throws JOSEException {
    return sign(ecJwk, validHeader(ecJwk).build(), validClaims(nonce).build());
  }

  private static JWSHeader.Builder validHeader(ECKey ecJwk) {
    return new JWSHeader.Builder(JWSAlgorithm.ES256)
        .type(CHALLENGE_JWT_TYPE)
        .keyID(ecJwk.getKeyID());
  }

  private static JWTClaimsSet.Builder validClaims(String nonce) {
    return new JWTClaimsSet.Builder()
        .claim("nonce", nonce)
        .audience(AUDIENCE)
        .subject(ACCOUNT_ID)
        .issueTime(new Date());
  }

  private static String sign(ECKey ecJwk, JWSHeader header, JWTClaimsSet claims)
      throws JOSEException {
    SignedJWT signedJwt = new SignedJWT(header, claims);
    signedJwt.sign(new ECDSASigner(ecJwk));
    return signedJwt.serialize();
  }

  private static ECKey generateKey() throws JOSEException {
    return new ECKeyGenerator(Curve.P_256)
        .keyID("123")
        .algorithm(Algorithm.NONE)
        .keyUse(KeyUse.SIGNATURE)
        .generate();
  }

  private String cachedNonce(ECKey ecJwk) {
    String nonce = AuthChallengeCacheValue.generate(ACCOUNT_ID, ecJwk).nonce();
    when(challengeCache.get(nonce)).thenReturn(Optional.of(fromNonce(nonce, ecJwk)));
    return nonce;
  }

  private Optional<ValidationResult> validateV0(String signedJwt) {
    return authService.validateChallenge(new ValidateAuthChallengeRequestDto(signedJwt));
  }

  private Optional<ValidationResult> validateV1(String signedJwt) {
    return authService.validateChallengeV1(signedJwt);
  }

  static AuthChallengeCacheValue fromNonce(String nonce, ECKey ecJwk) {
    return new AuthChallengeCacheValue(nonce, ACCOUNT_ID, ecJwk.toJSONString());
  }
}
