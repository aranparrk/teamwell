/** 서버가 문구를 주지 않았을 때(네트워크 끊김 등) 보여 줄 기본 문구 */
export const DEFAULT_ERROR_MESSAGE =
  "요청을 처리하지 못했어요. 잠시 후 다시 시도해 주세요.";

/**
 * 서버 오류 응답 {"error": {"code", "message", "fieldErrors"}}에서 코드를 꺼낸다(FE-14).
 * @returns {string | null} 예: "VALIDATION_FAILED". 서버 응답이 없으면 null
 */
export function getErrorCode(error) {
  return error?.response?.data?.error?.code ?? null;
}

/**
 * 화면에 보여 줄 오류 문구. error.message(영어 내부 문구) 대신 서버가 준 한국어 문구를 쓴다(FE-14, BE-16).
 */
export function getErrorMessage(error) {
  return error?.response?.data?.error?.message ?? DEFAULT_ERROR_MESSAGE;
}

/**
 * 입력 칸별 오류를 { 칸이름: 문구 } 모양으로 바꾼다. FormField의 error에 바로 넣을 수 있다.
 * @returns {Record<string, string>}
 */
export function getFieldErrors(error) {
  const fieldErrors = error?.response?.data?.error?.fieldErrors ?? [];
  return Object.fromEntries(
    fieldErrors.map(({ field, message }) => [field, message]),
  );
}
