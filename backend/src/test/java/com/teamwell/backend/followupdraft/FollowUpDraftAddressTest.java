package com.teamwell.backend.followupdraft;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * 안내 초안·안내 발송 주소의 접근 권한 테스트. MySQL이 필요하다.
 * 이 주소들은 보건 담당자만 쓸 수 있다.
 */
class FollowUpDraftAddressTest extends DraftTestBase {

    private static final Map<String, HttpMethod> ADDRESSES = new LinkedHashMap<>();

    static {
        ADDRESSES.put("/api/v1/follow-up-drafts", HttpMethod.GET);
        ADDRESSES.put("/api/v1/follow-up-drafts/999999999", HttpMethod.GET);
        ADDRESSES.put("/api/v1/follow-up-drafts/999999999#patch", HttpMethod.PATCH);
        ADDRESSES.put("/api/v1/follow-up-cases/999999999/drafts", HttpMethod.POST);
        ADDRESSES.put("/api/v1/follow-up-cases/999999999/guidances", HttpMethod.POST);
    }

    private MvcTestResult call(String address, HttpMethod method, String token) {
        var request = mvc.method(method).uri(address.replace("#patch", ""));
        if (token != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return request.contentType(MediaType.APPLICATION_JSON).content("{}").exchange();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-129 초안·초안 만들기·안내 발송 주소는 보건 담당자만 되고 로그인이 없으면 401, 그 밖의 역할은 403이다")
    void onlyHealthManager() {
        String employeeToken = login(EMPLOYEE1_EMAIL);
        String hrToken = login(HR_EMAIL);
        String operatorToken = login(OPERATOR_EMAIL);

        ADDRESSES.forEach((address, method) -> {
            String label = method + " " + address;
            assertThat(call(address, method, null)).as(label + " 로그인 없음").hasStatus(401);
            assertThat(call(address, method, employeeToken)).as(label + " 임직원").hasStatus(403);
            assertThat(call(address, method, hrToken)).as(label + " 인사 담당자").hasStatus(403);
            assertThat(call(address, method, operatorToken)).as(label + " 운영자").hasStatus(403);
            // 보건 담당자는 권한 검사를 지나므로 401·403이 아니다(없는 ID라 404나 400이 나온다).
            int status = call(address, method, healthToken).getResponse().getStatus();
            assertThat(status).as(label + " 보건 담당자").isNotIn(401, 403);
        });
    }
}
