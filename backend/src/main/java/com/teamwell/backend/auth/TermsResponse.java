package com.teamwell.backend.auth;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 가입 약관 조회 응답(API-AUTH-012).
 */
public record TermsResponse(
        @Schema(description = "지금 유효한 약관 목록")
        List<Item> items) {

    public static TermsResponse from(List<TermCatalog.Term> terms) {
        return new TermsResponse(terms.stream()
                .map(term -> new Item(term.code(), term.version(), term.title(), term.content(), term.required()))
                .toList());
    }

    public record Item(
            @Schema(description = "약관 종류", example = "SERVICE_TERMS")
            String termCode,

            @Schema(description = "약관 버전", example = "v0.1")
            String termVersion,

            @Schema(description = "약관 제목", example = "서비스 이용약관")
            String title,

            @Schema(description = "약관 본문", example = "예시 약관 본문")
            String content,

            @Schema(description = "필수 동의 여부", example = "true")
            boolean required) {
    }
}
