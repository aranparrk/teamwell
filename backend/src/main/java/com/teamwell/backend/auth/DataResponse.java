package com.teamwell.backend.auth;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 성공 응답을 {"data": ...}로 감싼다(AUTH 명세 1.2). 프론트 client.js가 response.data.data로 읽는다.
 * <p>
 * 공통 성공 응답 형식은 아직 팀 합의 전이라 AUTH 패키지에만 둔다.
 * TODO(#55): 팀이 공통 형식을 정하면 global로 옮긴다.
 *
 * @param <T> 감쌀 응답 DTO
 */
public record DataResponse<T>(
        @Schema(description = "정상 응답 본문")
        T data) {

    public static <T> DataResponse<T> of(T data) {
        return new DataResponse<>(data);
    }
}
