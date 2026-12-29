package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.UUID;

import jakarta.servlet.http.Cookie;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Google에 다녀오는 브라우저를 흉내 낸다. 시작 → 콜백 → 결과 교환을 순서대로 부르고 쿠키를 이어 준다.
 * 진짜 Google은 부르지 않고, 통신을 맡은 GoogleOAuthClient를 가짜로 바꿔 쓴다.
 */
class GoogleFlowTester {

    private final MockMvcTester mvc;
    private final ObjectMapper objectMapper;
    private final GoogleOAuthClient googleOAuthClient;

    GoogleFlowTester(MockMvcTester mvc, ObjectMapper objectMapper, GoogleOAuthClient googleOAuthClient) {
        this.mvc = mvc;
        this.objectMapper = objectMapper;
        this.googleOAuthClient = googleOAuthClient;
        when(googleOAuthClient.createAuthorizationRequest(any())).thenAnswer(invocation ->
                OAuth2AuthorizationRequest.authorizationCode()
                        .authorizationUri("https://accounts.google.test/auth")
                        .clientId("fake-client-id")
                        .redirectUri("http://localhost/callback")
                        .state(UUID.randomUUID().toString())
                        .build());
    }

    /** 다음 Google 인증에서 이 사용자를 골랐다고 정한다. */
    void chooseGoogleAccount(GoogleIdentity identity) {
        when(googleOAuthClient.authenticate(any(), any(), any())).thenReturn(identity);
    }

    MvcTestResult start(String accessToken, Map<String, Object> body) {
        var builder = mvc.post().uri("/api/v1/auth/google/authorizations")
                .header(AuthController.CSRF_HEADER, "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body));
        if (accessToken != null) {
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        }
        return builder.exchange();
    }

    /** 시작 응답의 Google 주소에서 state를 꺼내 Google이 돌려보낸 것처럼 부른다. */
    MvcTestResult returnFromGoogle(MvcTestResult started, String query) {
        assertThat(started).hasStatus(HttpStatus.OK);
        String url = data(started).path("authorizationUrl").asString();
        String state = url.replaceAll(".*[?&]state=([^&]+).*", "$1");
        return callback(started.getResponse().getCookie(GoogleLoginController.FLOW_COOKIE_NAME), state, query);
    }

    MvcTestResult callback(Cookie flowCookie, String state, String query) {
        var builder = mvc.get().uri("/api/v1/auth/google/callback?state=" + state + "&" + query);
        if (flowCookie != null) {
            builder.cookie(flowCookie);
        }
        MvcTestResult result = builder.exchange();
        assertThat(result).hasStatus(HttpStatus.SEE_OTHER)
                .headers().hasValue(HttpHeaders.LOCATION, "/auth/google/complete");
        return result;
    }

    MvcTestResult exchange(MvcTestResult callback) {
        return mvc.post().uri("/api/v1/auth/google/exchange")
                .header(AuthController.CSRF_HEADER, "1")
                .cookie(callback.getResponse().getCookie(GoogleLoginController.RESULT_COOKIE_NAME))
                .exchange();
    }

    /** 시작부터 결과 교환까지 한 번에 한다. */
    MvcTestResult run(String accessToken, Map<String, Object> body) {
        return exchange(returnFromGoogle(start(accessToken, body), "code=fake-code"));
    }

    JsonNode data(MvcTestResult result) {
        return objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("data");
    }
}
