import client from "./client";

/**
 * 검진 결과 목록(API-HEALTH-001, GET /api/v1/exam-submissions).
 * 검진 건마다 가장 나중에 낸 결과지 한 장씩 준다. 목록을 열어도 열람 기록은 남지 않는다.
 * @param {{ examYear?: number, examType?: string, reviewStatus?: string, needsCheck?: boolean, keyword?: string, page?: number, size?: number, sort?: string }} params 비어 있는 값은 보내지 않는다.
 * @returns {Promise<{ items: object[], page: number, size: number, totalCount: number, totalPages: number }>}
 * @throws 400 VALIDATION_FAILED, 403 FORBIDDEN(보건 담당자가 아님)
 */
export async function getExamSubmissions(params) {
  const response = await client.get("/exam-submissions", {
    params: Object.fromEntries(
      Object.entries(params).filter(
        ([, value]) => value !== undefined && value !== null && value !== "",
      ),
    ),
  });
  return response.data.data;
}

/**
 * 검진 결과 상세(API-HEALTH-002, GET /api/v1/exam-submissions/{id}).
 * 서버가 열람 기록(VIEW_RESULT)을 남긴 뒤에만 내용을 준다. 기록이 실패하면 500이라 내용도 받지 못한다.
 * @param {number} submissionId
 * @returns {Promise<object>} 직원, 판정, 검사 항목, 종합 소견, 검수 이력 등
 * @throws 404 RESOURCE_NOT_FOUND(없거나 다른 기업·퇴사 직원의 결과지), 500 INTERNAL_ERROR
 */
export async function getExamSubmission(submissionId) {
  const response = await client.get(`/exam-submissions/${submissionId}`);
  return response.data.data;
}

/**
 * 원본 PDF(API-HEALTH-003, GET /api/v1/exam-submissions/{id}/pdf).
 * 로그인 토큰이 필요해서 주소를 그대로 열 수 없으므로 파일로 받아 온다.
 * 서버가 열람 기록(보기 VIEW_PDF, 내려받기 DOWNLOAD_PDF)을 남긴 뒤에만 파일을 준다.
 * @param {number} submissionId
 * @param {boolean} download true면 내려받기, false면 화면에서 보기
 * @returns {Promise<{ blob: Blob, filename: string | null }>}
 * @throws 404, 500 등. 오류 본문(JSON)은 getErrorMessage가 읽을 수 있게 풀어서 던진다.
 */
export async function getExamSubmissionPdf(submissionId, download = false) {
  try {
    const response = await client.get(`/exam-submissions/${submissionId}/pdf`, {
      params: { download },
      responseType: "blob",
    });
    return {
      blob: response.data,
      filename: parseFilename(response.headers?.["content-disposition"]),
    };
  } catch (error) {
    await unwrapBlobError(error);
    throw error;
  }
}

/**
 * 결과지 승인·반려·승인 취소(API-HEALTH-004, POST /api/v1/exam-submissions/{id}/reviews).
 * 이력이 한 줄 쌓이고, 반려하면 직원에게 알림이 간다. 승인은 알림 없이 검수 완료로만 표시된다.
 * @param {number} submissionId
 * @param {{ action: "APPROVED" | "REJECTED" | "APPROVAL_REVOKED", reason?: string, examinedOn?: string, judgments?: string[] }} review
 *   반려·승인 취소는 reason이 필수(최대 500자). examinedOn(YYYY-MM-DD)·judgments는 승인할 때만, 못 읽은 값을 입력하거나 읽은 값을 고칠 때 보낸다.
 *   보낸 값으로 저장하고, 보내지 않은 값은 그대로 둔다. judgments는 고친 뒤의 전체 목록이다.
 * @returns {Promise<{ reviewId: number, submissionId: number, action: string, reviewStatus: string, reviewedAt: string, notificationId: number | null, deliveryStatus: string | null }>}
 * @throws 400 VALIDATION_FAILED, 403 FORBIDDEN(다른 보건 담당자가 있는데 본인 결과지), 404 RESOURCE_NOT_FOUND, 409 INVALID_STATE
 */
export async function reviewExamSubmission(submissionId, review) {
  const response = await client.post(
    `/exam-submissions/${submissionId}/reviews`,
    review,
  );
  return response.data.data;
}

// Content-Disposition의 filename*=UTF-8''...(한글 파일명)에서 파일 이름을 꺼낸다.
function parseFilename(disposition) {
  const encoded = disposition?.match(/filename\*=UTF-8''([^;]+)/i)?.[1];
  if (!encoded) return null;
  try {
    return decodeURIComponent(encoded);
  } catch {
    return null;
  }
}

// responseType이 blob이면 오류 본문(JSON)도 Blob으로 와서, 공통 오류 문구 함수가 읽도록 JSON으로 되돌린다.
async function unwrapBlobError(error) {
  const data = error?.response?.data;
  if (!(data instanceof Blob)) return;
  try {
    error.response.data = JSON.parse(await data.text());
  } catch {
    error.response.data = undefined;
  }
}
