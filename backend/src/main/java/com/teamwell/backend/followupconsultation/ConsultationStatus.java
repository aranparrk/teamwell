package com.teamwell.backend.followupconsultation;

/**
 * 상담 상태. DB에는 상태 칸이 없어 완료·취소 시각으로 계산한다.
 */
public enum ConsultationStatus {
    SCHEDULED,
    COMPLETED,
    CANCELED
}
