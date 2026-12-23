// AI 분석 및 검토 화면에서 쓰는 이름과 제한값. 제한은 API-HEALTH-014·015의 서버 제한과 같다.

// 안내문 최대 글자 수
export const GUIDANCE_BODY_MAX_LENGTH = 2000;

// 안내 제목 최대 글자 수와 처음 채워 두는 제목
export const GUIDANCE_TITLE_MAX_LENGTH = 200;
export const DEFAULT_GUIDANCE_TITLE = "건강검진 사후관리 안내";

// AI 원본에 들어 있는 이름 자리표시. 임시 값이라 AI 설계에서 정해지면 서버와 함께 바꾼다.
export const NAME_PLACEHOLDER_TEXT = "{employeeName}";

/**
 * 참고 근거 한 건을 화면 글자로 바꾼다. 근거의 모양은 RAG 설계서가 정하므로(미정),
 * 글자면 그대로, 객체면 title·source·name 중 먼저 있는 값을 쓴다.
 */
export function formatSourceReference(reference, index) {
  if (typeof reference === "string") return reference;
  return (
    reference?.title ??
    reference?.source ??
    reference?.name ??
    `참고 근거 ${index + 1}`
  );
}
