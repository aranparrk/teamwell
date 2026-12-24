package com.teamwell.backend.ops;

import java.time.LocalDateTime;

/** 기업코드 발급 결과(API-OPS-011). 내부 호출용이라 화면에 내보내는 응답 DTO가 아니다. */
public record CompanyCodeIssueResult(Long companyId, String companyCode, LocalDateTime issuedAt) {
}
