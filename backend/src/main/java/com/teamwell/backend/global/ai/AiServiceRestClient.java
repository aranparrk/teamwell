package com.teamwell.backend.global.ai;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * AI 서비스를 부르는 연결을 만든다. 호출마다 걸리는 시간이 달라 응답 제한 시간만 받는다.
 */
public final class AiServiceRestClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);

    private AiServiceRestClient() {
    }

    public static RestClient create(String baseUrl, String serviceToken, Duration readTimeout) {
        // uvicorn은 HTTP/1.1만 받는다. JDK 기본값은 HTTP/2 전환을 먼저 시도하므로 고정한다.
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(CONNECT_TIMEOUT)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(readTimeout);
        return RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("X-Service-Token", serviceToken)
                .requestFactory(requestFactory)
                .build();
    }
}
