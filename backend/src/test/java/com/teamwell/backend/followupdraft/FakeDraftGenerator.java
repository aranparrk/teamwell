package com.teamwell.backend.followupdraft;

import java.time.Duration;

import tools.jackson.databind.json.JsonMapper;

/**
 * 테스트용 가짜 AI. 실제 AI 서비스를 부르지 않고, 받은 요청을 기록하며 정해 둔 방식으로 답한다.
 * 모든 값은 명백한 가짜다(COM-08).
 */
public class FakeDraftGenerator implements DraftGenerator {

    public enum Mode {
        /** 정상 응답 */
        SUCCEED,
        /** AI 오류 */
        FAIL,
        /** 시간 초과 */
        TIME_OUT,
        /** 안내문이 빈 응답 */
        EMPTY_BODY
    }

    /** 실패 예외 메시지에 일부러 넣는 글자. 로그에 새는지 확인하는 데 쓴다. */
    public static final String FAILURE_MARKER = "응답원문마커-FAIL";

    /** 정상 응답 본문에 들어 있는 글자. 로그에 새는지 확인하는 데 쓴다. */
    public static final String BODY_MARKER = "본문마커-OK";

    public static final String BODY = "안녕하세요 {employeeName}님, 안내문(가짜) " + BODY_MARKER;

    private static final JsonMapper JSON = JsonMapper.builder().build();

    public Mode mode = Mode.SUCCEED;
    public int calls;
    public DraftGenerationRequest lastRequest;
    public Duration lastTimeout;
    /** AI가 답하기 전에 일어나는 일을 흉내 낸다. */
    public Runnable duringGenerate;

    public void reset() {
        mode = Mode.SUCCEED;
        calls = 0;
        lastRequest = null;
        lastTimeout = null;
        duringGenerate = null;
    }

    @Override
    public DraftGenerationResult generate(DraftGenerationRequest request, Duration timeout) {
        calls++;
        lastRequest = request;
        lastTimeout = timeout;
        if (duringGenerate != null) {
            duringGenerate.run();
        }
        return switch (mode) {
            case FAIL -> throw new DraftGenerationException(FAILURE_MARKER);
            case TIME_OUT -> throw new DraftGenerationTimeoutException(FAILURE_MARKER);
            case EMPTY_BODY -> new DraftGenerationResult("요약(가짜)", " ", null);
            case SUCCEED -> new DraftGenerationResult("요약(가짜)", BODY,
                    JSON.readTree("[{\"title\":\"가짜 지침\",\"url\":\"https://example.test/guide\"}]"));
        };
    }
}
