package com.teamwell.backend.followupdraft;

import java.time.Duration;

import org.springframework.stereotype.Component;

/**
 * 기본 구현. AI 서비스 호출 계약(주소·요청·응답 모양)이 아직 정해지지 않아 연결된 구현이 없다.
 * 그래서 초안 만들기는 성공한 것처럼 꾸미지 않고 항상 실패(503)로 끝난다(COM-07).
 * TODO: RAG 및 Agent 설계에서 호출 계약이 정해지면 실제 호출 구현으로 바꾼다.
 */
@Component
public class UnavailableDraftGenerator implements DraftGenerator {

    @Override
    public DraftGenerationResult generate(DraftGenerationRequest request, Duration timeout) {
        throw new DraftGenerationException("AI 서비스가 아직 연결되지 않았습니다.");
    }
}
