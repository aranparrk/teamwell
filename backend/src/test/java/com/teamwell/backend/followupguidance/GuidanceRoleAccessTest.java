package com.teamwell.backend.followupguidance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.teamwell.backend.followup.FollowUpTestBase;

/**
 * 안내 발송 이력·다시 보내기 주소는 보건 담당자만 쓸 수 있고, 공통 알림 주소는 역할로 막히지 않는지 확인한다(SecurityConfig).
 * 모든 값은 명백한 가짜다(COM-08).
 */
class GuidanceRoleAccessTest extends FollowUpTestBase {

    private MvcTestResult request(String method, String uri, String token) {
        var builder = switch (method) {
            case "POST" -> mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content("{}");
            case "PATCH" -> mvc.patch().uri(uri).contentType(MediaType.APPLICATION_JSON).content("{}");
            default -> mvc.get().uri(uri);
        };
        if (token != null) {
            builder = builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return builder.exchange();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-167 인사 담당자·임직원·운영자는 안내 발송 이력과 다시 보내기를 쓸 수 없어 403이고, 로그인하지 않으면 401이다")
    void onlyHealthManagerCanUseGuidanceApis() {
        String[][] targets = {
                {"GET", "/api/v1/follow-up-guidances"},
                {"GET", "/api/v1/follow-up-guidances/1"},
                {"POST", "/api/v1/notifications/1/deliveries"},
        };
        for (String email : new String[] {HR_EMAIL, EMPLOYEE1_EMAIL, OPERATOR_EMAIL}) {
            String token = login(email);
            for (String[] target : targets) {
                assertThat(request(target[0], target[1], token)).as(email + " " + target[1])
                        .hasStatus(HttpStatus.FORBIDDEN);
            }
        }
        for (String[] target : targets) {
            assertThat(request(target[0], target[1], null)).as(target[1]).hasStatus(HttpStatus.UNAUTHORIZED);
        }
        // 보건 담당자는 역할로 막히지 않는다(없는 알림이라 404).
        assertThat(request("POST", "/api/v1/notifications/999999999/deliveries", healthToken))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(request("GET", "/api/v1/follow-up-guidances", healthToken)).hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-168 공통 알림 주소(목록, 읽음 처리)는 새 역할 규칙에 걸리지 않아 임직원도 403·401이 아니다")
    void commonNotificationAddressesStayOpen() {
        String employeeToken = login(EMPLOYEE1_EMAIL);
        String[][] targets = {
                {"GET", "/api/v1/notifications"},
                {"PATCH", "/api/v1/notifications/1"},
        };
        for (String[] target : targets) {
            int status = request(target[0], target[1], employeeToken).getResponse().getStatus();
            // 공통 알림 API(COMMON-001·002)는 아직 없어 404나 405가 올 수 있다. 역할 때문에 막히면 안 된다.
            assertThat(status).as(target[1]).isNotIn(401, 403);
        }
    }
}
