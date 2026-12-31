import client from "./client";

/**
 * 검수 승인된 내 검진 결과 목록(API-EMP-008). 최근 검진일 순이다.
 * @param {{ examYear?: number, keyword?: string, page?: number, size?: number, sort?: string }} [params] page는 0부터
 * @returns {Promise<{ items: { submissionId: number, examYear: number, examType: string, examinedOn: string | null, judgments: string[] }[], page: number, size: number, totalCount: number, totalPages: number }>}
 * @throws 403 FORBIDDEN(현재 소속 없음)
 */
export async function getMyExamResults(params) {
  const response = await client.get("/employees/me/exam-results", { params });
  return response.data.data;
}

/**
 * 내 검진 결과 상세(API-EMP-009). 부를 때마다 서버가 열람 기록을 남긴다.
 * @param {number | string} submissionId
 * @returns {Promise<{ submissionId: number, examYear: number, examType: string, examinedOn: string | null, overallFinding: string | null, judgments: string[], items: object[] }>}
 * @throws 404 RESOURCE_NOT_FOUND(없음·승인되지 않음·다른 사람의 결과)
 */
export async function getMyExamResult(submissionId) {
  const response = await client.get(
    `/employees/me/exam-results/${submissionId}`,
  );
  return response.data.data;
}

/**
 * 이전 직장에서 승인된 내 검진 결과 목록(API-EMP-010). 부를 때마다 서버가 보여 준 결과의 열람 기록을 남긴다.
 * @param {{ keyword?: string, page?: number, size?: number, sort?: string }} [params] keyword는 회사명, page는 0부터
 * @returns {Promise<{ items: { submissionId: number, companyName: string, employmentEndedAt: string, examYear: number, examinedOn: string | null, judgments: string[] }[], page: number, size: number, totalCount: number, totalPages: number }>}
 * @throws 403 FORBIDDEN(현재 소속 없음)
 */
export async function getMyPreviousExamResults(params) {
  const response = await client.get("/employees/me/previous-exam-results", {
    params,
  });
  return response.data.data;
}
