package com.teamwell.backend.followupdraft;

import tools.jackson.databind.JsonNode;

/**
 * AI가 돌려준 초안.
 *
 * @param aiSummary AI 요약. 없을 수 있다.
 * @param generatedBody AI 원본 안내문
 * @param sourceReferences 참고 근거. 형식은 RAG 설계서가 정하므로 해석하지 않고 그대로 보관한다. 없을 수 있다.
 */
public record DraftGenerationResult(String aiSummary, String generatedBody, JsonNode sourceReferences) {
}
