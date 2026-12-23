import client from "./client";

/**
 * 내 검진 일정 목록 조회(API-EMP-002).
 * @param {{ examYear?: number, examType?: string, attendanceStatus?: string, page?: number, size?: number, sort?: string }} [params]
 * @returns {Promise<{ items: object[], page: number, size: number, totalCount: number, totalPages: number }>}
 */
export async function getExamAssignments(params) {
  const response = await client.get("/employees/me/exam-assignments", {
    params,
  });
  return response.data.data;
}
