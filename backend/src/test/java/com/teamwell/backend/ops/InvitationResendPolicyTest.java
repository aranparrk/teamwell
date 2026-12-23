package com.teamwell.backend.ops;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 재발송 제한(3분 대기, 5회, 24시간 차단)의 경계를 검증한다. */
class InvitationResendPolicyTest {

    private static final LocalDateTime FIRST = LocalDateTime.of(2026, 12, 23, 0, 0);
    // sends(6)의 마지막 발송, 즉 5번째 재발송 시각
    private static final LocalDateTime FIFTH_RESEND = FIRST.plusMinutes(50);

    @Test
    @DisplayName("API-OPS-004 발송 이력이 없으면 보낼 수 있다")
    void allowsWithoutHistory() {
        assertAllowed(List.of(), FIRST);
    }

    @Test
    @DisplayName("API-OPS-004 마지막 발송 3분 전에는 거부하고 3분이 되면 허용한다")
    void appliesCooldown() {
        assertBlocked(sends(1), FIRST.plusMinutes(3).minusSeconds(1));
        assertAllowed(sends(1), FIRST.plusMinutes(3));
    }

    @Test
    @DisplayName("API-OPS-004 최초 발송은 빼고 5번째 재발송까지 허용한다")
    void allowsFiveResends() {
        assertAllowed(sends(5), FIRST.plusHours(1));
    }

    @Test
    @DisplayName("API-OPS-004 5회를 쓰면 24시간 동안 막고 그 뒤에는 허용한다")
    void blocksForOneDayAfterFiveResends() {
        assertBlocked(sends(6), FIFTH_RESEND.plusHours(24).minusSeconds(1));
        assertAllowed(sends(6), FIFTH_RESEND.plusHours(24));
    }

    @Test
    @DisplayName("API-OPS-004 차단이 풀린 뒤에는 횟수를 다시 센다")
    void resetsCountAfterBlock() {
        List<LocalDateTime> history = sends(6);
        LocalDateTime afterBlock = FIRST.plusDays(2);
        history.add(afterBlock);

        assertAllowed(history, afterBlock.plusMinutes(3));
    }

    @Test
    @DisplayName("API-OPS-004 초기화 뒤 다시 5회를 쓰면 다시 막는다")
    void blocksAgainAfterReset() {
        List<LocalDateTime> history = sends(6);
        LocalDateTime afterBlock = FIRST.plusDays(2);
        for (int i = 0; i < 5; i++) {
            history.add(afterBlock.plusMinutes(10L * i));
        }

        assertBlocked(history, afterBlock.plusHours(2));
    }

    // 10분 간격의 발송 성공 이력. 첫 번째가 최초 발송이다.
    private List<LocalDateTime> sends(int count) {
        List<LocalDateTime> times = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            times.add(FIRST.plusMinutes(10L * i));
        }
        return times;
    }

    private void assertAllowed(List<LocalDateTime> history, LocalDateTime now) {
        assertThatCode(() -> InvitationResendPolicy.check(history, now)).doesNotThrowAnyException();
    }

    private void assertBlocked(List<LocalDateTime> history, LocalDateTime now) {
        assertThatThrownBy(() -> InvitationResendPolicy.check(history, now))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> org.assertj.core.api.Assertions.assertThat(ex.getErrorCode())
                                .isEqualTo(ErrorCode.RATE_LIMITED));
    }
}
