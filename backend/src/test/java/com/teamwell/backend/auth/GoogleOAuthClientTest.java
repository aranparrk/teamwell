package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

/**
 * Google 통신 테스트. 진짜 Google 대신 이 PC에 띄운 가짜 서버가 ID Token을 만들어 준다. 스프링과 DB 없이 돈다.
 */
class GoogleOAuthClientTest {

    private static final String CLIENT_ID = "fake-client-id";
    private static final String REDIRECT_URI = "http://localhost:5173/api/v1/auth/google/callback";
    private static final String CODE = "fake-code";

    private HttpServer server;
    private RSAKey publishedKey;
    private GoogleOAuthClient client;
    private OAuth2AuthorizationRequest authorizationRequest;

    private int tokenStatus = 200;
    private String tokenBody;
    private String receivedTokenRequest;

    @BeforeEach
    void startFakeGoogle() throws Exception {
        publishedKey = new RSAKeyGenerator(2048).keyID("fake-key").generate();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/token", exchange -> {
            receivedTokenRequest = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            respond(exchange, tokenStatus, tokenBody);
        });
        server.createContext("/keys", exchange ->
                respond(exchange, 200, new JWKSet(publishedKey.toPublicJWK()).toString()));
        server.start();
        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        ClientRegistration registration = CommonOAuth2Provider.GOOGLE.getBuilder("google")
                .clientId(CLIENT_ID)
                .clientSecret("fake-client-secret")
                .redirectUri(REDIRECT_URI)
                .scope("openid", "email")
                .tokenUri(baseUrl + "/token")
                .jwkSetUri(baseUrl + "/keys")
                .userInfoUri(null)
                .build();
        client = new GoogleOAuthClient(registration);
        authorizationRequest = client.createAuthorizationRequest(new MockHttpServletRequest());
    }

    @AfterEach
    void stopFakeGoogle() {
        server.stop(0);
    }

    @Test
    @DisplayName("UT-BE-AUTH-120 Google 주소에는 등록한 콜백 주소와 매번 새로 만든 state·nonce·PKCE 값이 들어간다")
    void createsAuthorizationUrl() {
        assertThat(authorizationRequest.getAuthorizationRequestUri())
                .startsWith("https://accounts.google.com/o/oauth2/v2/auth?")
                .contains("response_type=code", "scope=openid%20email", "redirect_uri=" + REDIRECT_URI, "state=",
                        "nonce=", "code_challenge=", "code_challenge_method=S256", "prompt=select_account")
                .doesNotContain("fake-client-secret");
        assertThat(client.createAuthorizationRequest(new MockHttpServletRequest()).getState())
                .isNotEqualTo(authorizationRequest.getState());
    }

    @Test
    @DisplayName("UT-BE-AUTH-121 코드를 ID Token으로 바꿔 검증하고 Google 사용자 값과 이메일을 꺼낸다")
    void readsVerifiedIdToken() throws Exception {
        tokenBody = tokenResponse(idToken(validClaims().build(), publishedKey));

        GoogleIdentity identity = authenticate();

        assertThat(identity).isEqualTo(new GoogleIdentity("fake-google-sub", "ut-google@teamwell.test", true));
        assertThat(receivedTokenRequest).contains("code=" + CODE, "code_verifier=");
    }

    @Test
    @DisplayName("UT-BE-AUTH-122 다른 앱용이거나 만료됐거나 nonce·서명이 맞지 않는 ID Token은 거절한다")
    void rejectsInvalidIdToken() throws Exception {
        RSAKey otherKey = new RSAKeyGenerator(2048).keyID("fake-key").generate();
        String[] invalidTokens = {
                idToken(validClaims().audience("other-client-id").build(), publishedKey),
                idToken(validClaims().issuer("https://fake-issuer.test").build(), publishedKey),
                idToken(validClaims().claim("nonce", "other-nonce").build(), publishedKey),
                idToken(validClaims().expirationTime(Date.from(Instant.now().minusSeconds(3600))).build(), publishedKey),
                idToken(validClaims().build(), otherKey)};

        for (String invalidToken : invalidTokens) {
            tokenBody = tokenResponse(invalidToken);
            assertThatThrownBy(this::authenticate).isInstanceOf(OAuth2AuthenticationException.class);
        }
    }

    @Test
    @DisplayName("UT-BE-AUTH-123 Google이 코드를 거절하거나 오류로 답하면 인증 실패로 알린다")
    void reportsTokenEndpointFailure() {
        tokenStatus = 400;
        tokenBody = "{\"error\": \"invalid_grant\"}";
        assertThatThrownBy(this::authenticate).isInstanceOf(OAuth2AuthenticationException.class);

        tokenStatus = 500;
        tokenBody = "fake server error";
        assertThatThrownBy(this::authenticate).isInstanceOf(OAuth2AuthenticationException.class);

        server.stop(0);
        assertThatThrownBy(this::authenticate).isInstanceOf(OAuth2AuthenticationException.class);
    }

    @Test
    @DisplayName("UT-BE-AUTH-124 Google 설정값이 비어 있어도 객체는 만들어지고 시작할 때 503 SERVICE_UNAVAILABLE이다")
    void missingSettingsAreReportedOnStart() {
        GoogleOAuthClient notConfigured = new GoogleOAuthClient("", "", "");

        assertThatThrownBy(() -> notConfigured.createAuthorizationRequest(new MockHttpServletRequest()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SERVICE_UNAVAILABLE));
    }

    private GoogleIdentity authenticate() {
        return client.authenticate(authorizationRequest, CODE, authorizationRequest.getState());
    }

    private JWTClaimsSet.Builder validClaims() {
        Instant now = Instant.now();
        return new JWTClaimsSet.Builder()
                .issuer("https://accounts.google.com")
                .audience(CLIENT_ID)
                .subject("fake-google-sub")
                .claim("email", "ut-google@teamwell.test")
                .claim("email_verified", true)
                // Google에는 nonce의 해시를 보내고, ID Token에는 그 값이 그대로 돌아온다.
                .claim("nonce", authorizationRequest.getAdditionalParameters().get("nonce"))
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(300)));
    }

    private static String idToken(JWTClaimsSet claims, RSAKey key) throws Exception {
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims);
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }

    private static String tokenResponse(String idToken) {
        return """
                {"access_token": "fake-google-access-token", "token_type": "Bearer", "expires_in": 300,
                 "scope": "openid email", "id_token": "%s"}
                """.formatted(idToken);
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
