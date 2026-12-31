package com.teamwell.backend.global.message;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.concurrent.CountDownLatch;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * 솔라피 발송 테스트. 진짜 솔라피 대신 이 PC에 띄운 가짜 서버로 요청을 받는다. 문자는 나가지 않고 스프링과 DB 없이 돈다.
 */
@ExtendWith(OutputCaptureExtension.class)
class SolapiSmsSenderTest {

    private static final String API_KEY = "fake-api-key";
    private static final String API_SECRET = "fake-api-secret";
    private static final String PHONE_NUMBER = "01000000000";
    private static final String CONTENT = "인증번호 [123456]";
    private static final Pattern AUTHORIZATION = Pattern.compile(
            "HMAC-SHA256 apiKey=fake-api-key, date=(\\S+), salt=([0-9a-f]{32}), signature=([0-9a-f]{64})");

    private final CountDownLatch testFinished = new CountDownLatch(1);
    private HttpServer server;
    private SolapiSmsSender sender;

    private int status = 200;
    private String responseBody;
    private boolean silent;
    private String receivedPath;
    private String receivedAuthorization;
    private String receivedBody;

    @BeforeEach
    void startFakeSolapi() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            receivedPath = exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath();
            receivedAuthorization = exchange.getRequestHeaders().getFirst("Authorization");
            receivedBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (silent) {
                waitForTestEnd();
            } else {
                byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        server.start();
        sender = new SolapiSmsSender("http://127.0.0.1:" + server.getAddress().getPort(),
                API_KEY, API_SECRET, "010-1111-1111", Duration.ofMillis(500));
    }

    @AfterEach
    void stopFakeSolapi() {
        testFinished.countDown();
        server.stop(0);
    }

    @Test
    @DisplayName("UT-BE-COMMON-020 서명한 인증 헤더와 함께 받는 번호·발신번호·내용을 단문 문자로 요청한다")
    void sendsSignedRequest() throws Exception {
        responseBody = """
                {"failedMessageList": [], "groupInfo": {"status": "SENDING",
                 "count": {"total": 1, "registeredFailed": 0, "registeredSuccess": 1}}}
                """;

        sender.send(PHONE_NUMBER, CONTENT);

        assertThat(receivedPath).isEqualTo("POST /messages/v4/send-many/detail");
        assertThat(receivedBody).contains("\"to\":\"01000000000\"", "\"from\":\"01011111111\"",
                "\"text\":\"인증번호 [123456]\"", "\"type\":\"SMS\"");
        Matcher authorization = AUTHORIZATION.matcher(receivedAuthorization);
        assertThat(authorization.matches()).isTrue();
        assertThat(Instant.parse(authorization.group(1))).isCloseTo(
                Instant.now(), within(1, ChronoUnit.MINUTES));
        assertThat(authorization.group(3)).isEqualTo(sign(authorization.group(1) + authorization.group(2)));
        assertThat(receivedAuthorization + receivedBody).doesNotContain(API_SECRET);
    }

    @Test
    @DisplayName("UT-BE-COMMON-021 200이어도 문자가 접수되지 않았으면 MessageSendException이고 상태 코드만 로그에 남긴다")
    void rejectsUnregisteredMessage(CapturedOutput output) {
        responseBody = """
                {"failedMessageList": [{"to": "01000000000", "from": "01011111111", "statusCode": "3040",
                 "statusMessage": "등록되지 않은 발신번호입니다."}],
                 "groupInfo": {"count": {"total": 1, "registeredFailed": 1, "registeredSuccess": 0}}}
                """;

        assertSendFailsWithoutLeak(output);
        assertThat(output.getAll()).contains("3040");
    }

    @Test
    @DisplayName("UT-BE-COMMON-022 솔라피가 오류로 답하면 MessageSendException이고 전화번호·인증번호·키는 로그에 남지 않는다")
    void reportsErrorResponseWithoutSecrets(CapturedOutput output) {
        status = 403;
        responseBody = """
                {"errorCode": "SignatureDoesNotMatch", "errorMessage": "fake-api-key 01000000000 인증번호 [123456]"}
                """;
        assertSendFailsWithoutLeak(output);
        assertThat(output.getAll()).contains("403", "SignatureDoesNotMatch");

        status = 502;
        responseBody = "<html>fake server error</html>";
        assertSendFailsWithoutLeak(output);
        assertThat(output.getAll()).contains("502");
    }

    @Test
    @DisplayName("UT-BE-COMMON-023 솔라피가 제한 시간 안에 답하지 않거나 연결되지 않으면 MessageSendException이다")
    void reportsTimeoutAndConnectionFailure(CapturedOutput output) {
        silent = true;
        assertSendFailsWithoutLeak(output);

        testFinished.countDown();
        server.stop(0);
        assertSendFailsWithoutLeak(output);
    }

    private void assertSendFailsWithoutLeak(CapturedOutput output) {
        assertThatThrownBy(() -> sender.send(PHONE_NUMBER, CONTENT))
                .isInstanceOf(MessageSendException.class)
                .hasNoCause()
                .hasMessage("문자를 보내지 못했습니다.");
        assertThat(output.getAll()).doesNotContain(PHONE_NUMBER, "123456", API_KEY, API_SECRET);
    }

    private void waitForTestEnd() {
        try {
            testFinished.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String sign(String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(API_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    }
}
