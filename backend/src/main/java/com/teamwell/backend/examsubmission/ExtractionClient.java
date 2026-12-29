package com.teamwell.backend.examsubmission;

import java.net.ConnectException;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * 결과지 PDF를 AI 서비스로 보내 읽게 한다. AI 서비스는 우리 서버 안에만 있고, 결과지를 외부로 보내지 않는다.
 */
@Component
public class ExtractionClient {

    private static final Logger log = LoggerFactory.getLogger(ExtractionClient.class);

    static final String TIMEOUT = "TIMEOUT";

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);

    private final RestClient restClient;

    public ExtractionClient(@Value("${teamwell.ai.base-url}") String baseUrl,
            @Value("${teamwell.ai.service-token}") String serviceToken,
            @Value("${teamwell.extraction.timeout}") Duration timeout) {
        // uvicorn은 HTTP/1.1만 받는다. JDK 기본값은 HTTP/2 전환을 먼저 시도하므로 고정한다.
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(CONNECT_TIMEOUT)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(timeout);
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("X-Service-Token", serviceToken)
                .requestFactory(requestFactory)
                .build();
    }

    /**
     * PDF 한 개를 읽게 한다. 제한 시간 안에 답이 없으면 FAILED/TIMEOUT 결과를 돌려준다.
     *
     * @throws ExtractionUnavailableException 연결하지 못했거나 AI 서비스가 401·503으로 답했을 때. 나중에 다시 시도한다.
     * @throws org.springframework.web.client.RestClientException 그 밖의 오류
     */
    public ExtractionResult extract(byte[] pdf) {
        try {
            return restClient.post()
                    .uri("/internal/extractions")
                    .contentType(MediaType.APPLICATION_PDF)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(pdf)
                    .retrieve()
                    .body(ExtractionResult.class);
        } catch (HttpClientErrorException.Unauthorized e) {
            log.warn("AI 서비스가 토큰을 거절했습니다(401). 백엔드와 AI 서비스의 AI_SERVICE_TOKEN이 같은지 확인해 주세요.");
            throw new ExtractionUnavailableException("AI 서비스가 토큰을 거절했습니다.");
        } catch (HttpServerErrorException e) {
            if (e.getStatusCode().isSameCodeAs(HttpStatus.SERVICE_UNAVAILABLE)) {
                throw new ExtractionUnavailableException("AI 서비스가 준비되지 않았습니다.");
            }
            throw e;
        } catch (ResourceAccessException e) {
            // 연결 시간 초과는 응답 시간 초과의 하위 타입이라 먼저 확인한다.
            Throwable cause = e.getCause();
            if (cause instanceof ConnectException || cause instanceof HttpConnectTimeoutException) {
                throw new ExtractionUnavailableException("AI 서비스에 연결하지 못했습니다.");
            }
            if (cause instanceof HttpTimeoutException) {
                return ExtractionResult.failed(TIMEOUT);
            }
            throw e;
        }
    }
}
