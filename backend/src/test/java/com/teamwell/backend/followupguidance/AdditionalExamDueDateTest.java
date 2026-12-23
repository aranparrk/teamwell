package com.teamwell.backend.followupguidance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 추가검진 제출 기한 계산 테스트. 날짜 계산만 하므로 DB가 필요 없다.
 */
class AdditionalExamDueDateTest {

    private static final Set<LocalDate> NO_HOLIDAYS = Set.of();

    @Test
    @DisplayName("UT-BE-HEALTH-122 30일째가 평일이면 그날이 제출 기한이다")
    void weekdayStays() {
        // 2027-01-04(월) + 30일 = 2027-02-03(수)
        assertThat(AdditionalExamDueDate.calculate(LocalDate.of(2027, 1, 4), date -> false))
                .isEqualTo(LocalDate.of(2027, 2, 3));
    }

    @Test
    @DisplayName("UT-BE-HEALTH-123 30일째가 토요일이나 일요일이면 다음 월요일이다")
    void weekendMovesToMonday() {
        // 2026-12-31 + 30일 = 2027-01-30(토), 2027-01-01 + 30일 = 2027-01-31(일)
        assertThat(AdditionalExamDueDate.calculate(LocalDate.of(2026, 12, 31), date -> false))
                .isEqualTo(LocalDate.of(2027, 2, 1));
        assertThat(AdditionalExamDueDate.calculate(LocalDate.of(2027, 1, 1), date -> false))
                .isEqualTo(LocalDate.of(2027, 2, 1));
    }

    @Test
    @DisplayName("UT-BE-HEALTH-124 30일째가 공휴일이거나 연휴 안이면 그 뒤 첫 평일이다")
    void holidayMovesToNextWeekday() {
        // 30일째 2027-02-03(수)이 공휴일이면 목요일
        assertThat(AdditionalExamDueDate.calculate(LocalDate.of(2027, 1, 4), LocalDate.of(2027, 2, 3)::equals))
                .isEqualTo(LocalDate.of(2027, 2, 4));
        // 30일째 2027-02-05(금)부터 2027-02-08(월)까지 연휴면 화요일
        Set<LocalDate> longHoliday = Set.of(LocalDate.of(2027, 2, 5), LocalDate.of(2027, 2, 6),
                LocalDate.of(2027, 2, 7), LocalDate.of(2027, 2, 8));
        assertThat(AdditionalExamDueDate.calculate(LocalDate.of(2027, 1, 6), longHoliday::contains))
                .isEqualTo(LocalDate.of(2027, 2, 9));
    }

    @Test
    @DisplayName("UT-BE-HEALTH-125 보낸 시각은 한국 날짜로 바꿔 센다(UTC 15시부터는 한국의 다음 날)")
    void usesSeoulDate() {
        // UTC 2027-01-03 15:30은 한국 2027-01-04 00:30이라 30일 뒤는 2027-02-03
        assertThat(AdditionalExamDueDate.fromSentAt(Instant.parse("2027-01-03T15:30:00Z"), NO_HOLIDAYS))
                .isEqualTo(LocalDate.of(2027, 2, 3));
        // 그보다 1초 전이면 한국 2027-01-03 23:59라 30일 뒤는 2027-02-02
        assertThat(AdditionalExamDueDate.fromSentAt(Instant.parse("2027-01-03T14:59:59Z"), NO_HOLIDAYS))
                .isEqualTo(LocalDate.of(2027, 2, 2));
        assertThat(AdditionalExamDueDate.firstCandidate(Instant.parse("2027-01-03T15:30:00Z")))
                .isEqualTo(LocalDate.of(2027, 2, 3));
    }

    @Test
    @DisplayName("UT-BE-HEALTH-126 월말·연말·윤년 2월 말 경계에서도 30일을 정확히 센다")
    void monthAndYearBoundaries() {
        assertThat(AdditionalExamDueDate.calculate(LocalDate.of(2026, 12, 1), date -> false))
                .isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(AdditionalExamDueDate.calculate(LocalDate.of(2028, 1, 30), date -> false))
                .isEqualTo(LocalDate.of(2028, 2, 29));
        assertThat(AdditionalExamDueDate.DAYS).isEqualTo(30);
    }
}
