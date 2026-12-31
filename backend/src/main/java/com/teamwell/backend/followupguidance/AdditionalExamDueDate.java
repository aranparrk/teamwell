package com.teamwell.backend.followupguidance;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;
import java.util.function.Predicate;

/**
 * 추가검진 결과지 제출 기한 계산. 안내를 보낸 날부터 30일이고, 마지막 날이 주말이나 공휴일이면 다음 평일이다
 * (민법 제161조, 서비스 정책 v0.4 수정안). 날짜는 한국(Asia/Seoul) 기준이다.
 * 기한은 안내를 보낼 때 한 번 계산해 저장하고, 그 뒤 공휴일 정보가 바뀌어도 다시 계산하지 않는다.
 * 기한 계산은 백엔드의 이 한 곳에서만 한다(HEALTH 명세 API-HEALTH-015).
 */
public final class AdditionalExamDueDate {

    /** 안내를 보낸 날부터 센 제출 기간(일). */
    public static final int DAYS = 30;

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private AdditionalExamDueDate() {
    }

    /** 안내를 보낸 시각(UTC 순간)을 한국 날짜로 바꿔 기한을 계산한다. */
    public static LocalDate fromSentAt(Instant sentAt, Set<LocalDate> holidays) {
        return calculate(LocalDate.ofInstant(sentAt, SEOUL), holidays::contains);
    }

    /** 한국 날짜 sendDate에 보낸 안내의 제출 기한. */
    public static LocalDate calculate(LocalDate sendDate, Predicate<LocalDate> isHoliday) {
        LocalDate dueOn = sendDate.plusDays(DAYS);
        while (!isBusinessDay(dueOn, isHoliday)) {
            dueOn = dueOn.plusDays(1);
        }
        return dueOn;
    }

    /** 기한 계산에 필요한 휴일 조회 범위의 첫날. 30일째 날이다. */
    public static LocalDate firstCandidate(Instant sentAt) {
        return LocalDate.ofInstant(sentAt, SEOUL).plusDays(DAYS);
    }

    /** 주말도 공휴일도 아닌 날인지. */
    public static boolean isBusinessDay(LocalDate date, Predicate<LocalDate> isHoliday) {
        return date.getDayOfWeek() != DayOfWeek.SATURDAY && date.getDayOfWeek() != DayOfWeek.SUNDAY
                && !isHoliday.test(date);
    }
}
