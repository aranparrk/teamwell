package com.teamwell.backend.followupdraft;

import java.time.Duration;

/**
 * AI 서비스에게 안내문 초안을 만들게 하는 곳. 서비스는 이 인터페이스만 알고, AI 서비스를 어떤 주소로 어떤 모양으로
 * 부를지는 구현이 정한다. 그 계약은 RAG 및 Agent 설계에서 정해지므로 아직 실제 구현이 없다.
 * <p>
 * 구현이 지킬 것:
 * <ul>
 *   <li>{@code timeout} 안에 답을 받지 못하면 {@link DraftGenerationTimeoutException}을 던진다.</li>
 *   <li>그 밖의 실패는 {@link DraftGenerationException}으로 던진다.</li>
 *   <li>예외 메시지와 원인에 AI 요청·응답 내용을 담지 않는다. 건강정보가 로그에 남는 것을 막기 위해서다(COM-08).</li>
 *   <li>외부로 나가는 내용에서 개인정보를 제거하는 일은 호출하는 쪽({@link DraftGenerationRequest})이
 *       이름·사번·생년월일을 아예 담지 않는 것으로 지킨다(PY-11).</li>
 * </ul>
 */
public interface DraftGenerator {

    DraftGenerationResult generate(DraftGenerationRequest request, Duration timeout);
}
