package com.teamwell.backend.auth;

import java.time.Duration;

import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.authentication.OAuth2LoginAuthenticationToken;
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.client.oidc.authentication.OidcAuthorizationCodeAuthenticationProvider;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationExchange;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationResponse;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

/**
 * Google과 직접 통신하는 부분. 인증 주소 만들기, 코드 교환, ID Token 검증은 Spring Security OAuth2 Client에 맡긴다(BE-25).
 * <p>
 * 기본 제공 oauth2Login 필터는 서버 세션(HttpSession)에 상태를 저장하고 로그인만 다룬다.
 * 여기서는 가입·연결도 함께 처리하고 세션을 쓰지 않으므로 필요한 부품만 가져다 쓴다.
 */
@Component
public class GoogleOAuthClient {

    private static final String REGISTRATION_ID = "google";
    private static final String NOT_CONFIGURED_MESSAGE = "지금은 Google 로그인을 사용할 수 없습니다.";
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    /** 설정값이 비어 있으면 null. .env를 아직 채우지 않은 PC와 CI에서도 서버는 켜져야 한다. */
    private final ClientRegistration registration;
    private final OidcAuthorizationCodeAuthenticationProvider authenticationProvider;

    @Autowired
    public GoogleOAuthClient(
            @Value("${teamwell.auth.google.client-id}") String clientId,
            @Value("${teamwell.auth.google.client-secret}") String clientSecret,
            @Value("${teamwell.auth.google.redirect-uri}") String redirectUri
    ) {
        this(createRegistration(clientId, clientSecret, redirectUri));
    }

    /** 테스트에서 가짜 Google 서버 주소를 끼울 때 쓴다. */
    GoogleOAuthClient(ClientRegistration registration) {
        this.registration = registration;
        RestClientAuthorizationCodeTokenResponseClient tokenResponseClient =
                new RestClientAuthorizationCodeTokenResponseClient();
        tokenResponseClient.setRestClient(createRestClient());
        this.authenticationProvider =
                new OidcAuthorizationCodeAuthenticationProvider(tokenResponseClient, new OidcUserService());
    }

    /**
     * Google로 보낼 인증 요청을 만든다. state·nonce·PKCE 값은 요청마다 새로 만들어진다.
     *
     * @throws BusinessException 503 SERVICE_UNAVAILABLE: Google 설정값이 비어 있음
     */
    public OAuth2AuthorizationRequest createAuthorizationRequest(HttpServletRequest httpRequest) {
        if (registration == null) {
            throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE, NOT_CONFIGURED_MESSAGE);
        }
        DefaultOAuth2AuthorizationRequestResolver resolver = new DefaultOAuth2AuthorizationRequestResolver(
                new InMemoryClientRegistrationRepository(registration));
        resolver.setAuthorizationRequestCustomizer(OAuth2AuthorizationRequestCustomizers.withPkce()
                // 여러 Google 계정에 로그인된 브라우저에서 어느 계정을 쓸지 항상 고르게 한다.
                .andThen(builder -> builder.additionalParameters(
                        parameters -> parameters.put("prompt", "select_account"))));
        return resolver.resolve(httpRequest, REGISTRATION_ID);
    }

    /**
     * 콜백으로 받은 코드를 Google에서 ID Token으로 바꾸고 검증한다.
     * state 일치, 서명, 발급자(iss), 대상(aud), 만료(exp), nonce를 라이브러리가 확인한다.
     *
     * @param authorizationRequest 시작할 때 만들어 보관해 둔 요청
     * @throws OAuth2AuthenticationException 코드 교환 실패, 또는 검증 실패
     */
    public GoogleIdentity authenticate(OAuth2AuthorizationRequest authorizationRequest, String code, String state) {
        OAuth2AuthorizationResponse response = OAuth2AuthorizationResponse.success(code)
                .redirectUri(authorizationRequest.getRedirectUri())
                .state(state)
                .build();
        OidcUser user = (OidcUser) authenticationProvider.authenticate(new OAuth2LoginAuthenticationToken(
                registration, new OAuth2AuthorizationExchange(authorizationRequest, response))).getPrincipal();
        return new GoogleIdentity(user.getSubject(), user.getEmail(), Boolean.TRUE.equals(user.getEmailVerified()));
    }

    private static ClientRegistration createRegistration(String clientId, String clientSecret, String redirectUri) {
        if (!StringUtils.hasText(clientId) || !StringUtils.hasText(clientSecret)
                || !StringUtils.hasText(redirectUri)) {
            return null;
        }
        return CommonOAuth2Provider.GOOGLE.getBuilder(REGISTRATION_ID)
                .clientId(clientId.trim())
                .clientSecret(clientSecret.trim())
                .redirectUri(redirectUri.trim())
                // 이름·사진은 쓰지 않으므로 요청하지 않는다. 이메일은 ID Token에 들어 있어 추가 조회도 필요 없다.
                .scope("openid", "email")
                .userInfoUri(null)
                .build();
    }

    /** Google이 응답하지 않을 때 요청이 계속 매달려 있지 않게 제한 시간을 둔다. */
    private static RestClient createRestClient() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(TIMEOUT);
        requestFactory.setReadTimeout(TIMEOUT);
        OAuth2ErrorResponseErrorHandler errorHandler = new OAuth2ErrorResponseErrorHandler();
        return RestClient.builder()
                .requestFactory(requestFactory)
                .configureMessageConverters(converters -> converters
                        .addCustomConverter(new FormHttpMessageConverter())
                        .addCustomConverter(new OAuth2AccessTokenResponseHttpMessageConverter()))
                .defaultStatusHandler(HttpStatusCode::isError, (request, response) ->
                        errorHandler.handleError(request.getURI(), request.getMethod(), response))
                .build();
    }
}
