const PROFILE_FIELD_PREFIX = "profile.";

/**
 * 서버는 명부 정보 칸의 오류를 "profile.phoneNumber"처럼 준다. 그 오류만 골라 앞부분을 떼고 칸 이름만 남긴다.
 * @param {Record<string, string>} fieldErrors
 * @returns {Record<string, string>}
 */
export default function pickProfileErrors(fieldErrors) {
  return Object.fromEntries(
    Object.entries(fieldErrors)
      .filter(([field]) => field.startsWith(PROFILE_FIELD_PREFIX))
      .map(([field, message]) => [
        field.slice(PROFILE_FIELD_PREFIX.length),
        message,
      ]),
  );
}
