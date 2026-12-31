package com.teamwell.backend.healthcontent;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.sun.net.httpserver.HttpServer;

@ExtendWith(OutputCaptureExtension.class)
class HealthContentSchedulerTest {

    @Test
    @DisplayName("UT-BE-HEALTH-245 건강정보 동기화에 실패가 섞이면 경고 로그에 콘텐츠 번호와 이유를 남긴다")
    void logsFailedContents(CapturedOutput output) throws IOException {
        List<String> requests = new ArrayList<>();
        HttpServer ai = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        ai.createContext("/", exchange -> {
            requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath() + " "
                    + exchange.getRequestHeaders().getFirst("X-Service-Token"));
            byte[] body = """
                    {"checked":24,"added":3,"deactivated":2,"unchanged":291,
                     "failed":[{"contentId":"1111","reason":"KDCA_UNAVAILABLE"}]}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream stream = exchange.getResponseBody()) {
                stream.write(body);
            }
        });
        ai.start();
        try {
            scheduler(ai.getAddress().getPort()).sync();
        } finally {
            ai.stop(0);
        }

        assertThat(requests).containsExactly("POST /internal/health-contents/sync fake-service-token");
        assertThat(output).contains("WARN", "1111", "KDCA_UNAVAILABLE", "추가 3");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-246 AI 서비스에 연결하지 못해도 예외 없이 끝나 다음 예약이 돈다")
    void survivesUnreachableAiService(CapturedOutput output) throws IOException {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        HealthContentScheduler scheduler = scheduler(closedPort);

        scheduler.sync();

        assertThat(output).contains("WARN", "건강정보 동기화를 하지 못했습니다");
    }

    private HealthContentScheduler scheduler(int port) {
        return new HealthContentScheduler(
                new HealthContentSyncService("http://127.0.0.1:" + port, "fake-service-token"));
    }
}
