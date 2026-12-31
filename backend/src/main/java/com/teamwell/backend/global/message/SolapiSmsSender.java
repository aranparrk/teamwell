package com.teamwell.backend.global.message;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * 솔라피(SOLAPI)로 문자를 실제로 보낸다. 솔라피 설정값이 모두 있을 때만 {@link SmsSenderConfig}가 만든다.
 * <p>
 * 실패하면 원인을 찾을 수 있게 업체 오류 코드만 로그에 남긴다.
 * 업체 응답 본문에는 전화번호가 들어 있을 수 있어 로그에도 예외에도 넣지 않는다.
 */
public class SolapiSmsSender implements SmsSender {

    static final String BASE_URL = "https://api.solapi.com";

    private static final Logger log = LoggerFactory.getLogger(SolapiSmsSender.class);
    private static final String SEND_PATH = "/messages/v4/send-many/detail";
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
    private static final String FAILED_MESSAGE = "문자를 보내지 못했습니다.";
    private static final String UNKNOWN_CODE = "알 수 없음";

    private final RestClient restClient;
    private final String apiKey;
    private final String apiSecret;
    private final String senderNumber;

    /**
     * @param senderNumber 솔라피에 등록한 발신번호. 하이픈은 있어도 된다
     * @param timeout 솔라피의 응답을 기다리는 시간
     */
    SolapiSmsSender(String baseUrl, String apiKey, String apiSecret, String senderNumber, Duration timeout) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
        requestFactory.setReadTimeout(timeout);
        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory).build();
        this.apiKey = apiKey;
        this.apiSecret = apiSecret;
        this.senderNumber = senderNumber.replace("-", "");
    }

    /**
     * 단문 문자(SMS)로만 보낸다. 90바이트(한글 45자)를 넘으면 업체가 거절한다.
     * 응답을 기다리다 시간이 지나면 실패로 본다. 드물게 실패로 답했는데 문자는 도착할 수 있다.
     *
     * @throws MessageSendException 업체가 접수를 거절했거나 연결·응답 시간 초과
     */
    @Override
    public void send(String phoneNumber, String content) {
        SendResponse response;
        try {
            response = restClient.post()
                    .uri(SEND_PATH)
                    .header(HttpHeaders.AUTHORIZATION, createAuthorization())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new SendRequest(List.of(new Message(phoneNumber, senderNumber, content, "SMS"))))
                    .retrieve()
                    .body(SendResponse.class);
        } catch (RestClientResponseException e) {
            log.warn("솔라피가 문자 요청을 거절했습니다. HTTP 상태={}, 오류 코드={}",
                    e.getStatusCode().value(), readErrorCode(e));
            throw new MessageSendException(FAILED_MESSAGE);
        } catch (RestClientException e) {
            log.warn("솔라피와 통신하지 못했습니다. 원인={}", e.getMostSpecificCause().getClass().getSimpleName());
            throw new MessageSendException(FAILED_MESSAGE);
        }
        checkAccepted(response);
    }

    /** HTTP 200이어도 발신번호 미등록 등으로 접수되지 않을 수 있어, 접수된 건수까지 확인한다. */
    private void checkAccepted(SendResponse response) {
        if (response != null && response.groupInfo() != null && response.groupInfo().count() != null
                && response.groupInfo().count().registeredSuccess() == 1) {
            return;
        }
        String statusCode = UNKNOWN_CODE;
        if (response != null && response.failedMessageList() != null && !response.failedMessageList().isEmpty()) {
            statusCode = response.failedMessageList().getFirst().statusCode();
        }
        log.warn("솔라피가 문자를 접수하지 않았습니다. 상태 코드={}", statusCode);
        throw new MessageSendException(FAILED_MESSAGE);
    }

    private String readErrorCode(RestClientResponseException e) {
        try {
            ErrorResponse error = e.getResponseBodyAs(ErrorResponse.class);
            return error == null || error.errorCode() == null ? UNKNOWN_CODE : error.errorCode();
        } catch (RuntimeException unreadable) {
            // 오류 본문이 JSON이 아닐 때(점검 화면 등). 로그용 값이라 읽지 못해도 발송 실패는 그대로 알린다.
            return UNKNOWN_CODE;
        }
    }

    /** 솔라피 API Key 인증 헤더. 시각과 매번 다른 salt를 API Secret으로 서명한다. 시크릿 자체는 보내지 않는다. */
    private String createAuthorization() {
        String date = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
        String salt = UUID.randomUUID().toString().replace("-", "");
        return "HMAC-SHA256 apiKey=%s, date=%s, salt=%s, signature=%s"
                .formatted(apiKey, date, salt, sign(date + salt));
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(apiSecret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 서명을 만들지 못했습니다.", e);
        }
    }

    private record SendRequest(List<Message> messages) {
    }

    private record Message(String to, String from, String text, String type) {
    }

    private record SendResponse(List<FailedMessage> failedMessageList, GroupInfo groupInfo) {
    }

    private record FailedMessage(String statusCode) {
    }

    private record GroupInfo(Count count) {
    }

    private record Count(int registeredSuccess) {
    }

    private record ErrorResponse(String errorCode) {
    }
}
