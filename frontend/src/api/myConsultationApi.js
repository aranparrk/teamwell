import client from "./client";

/**
 * 내 상담 일정 목록(API-EMP-014). 상담 시각이 늦은 순이다. 보건 담당자의 완료 메모는 오지 않는다.
 * @param {{ status?: "SCHEDULED" | "COMPLETED" | "CANCELED", page?: number, size?: number, sort?: string }} [params] page는 0부터, size는 최대 100
 * @returns {Promise<{ items: { consultationId: number, caseId: number, scheduledAt: string, location: string, status: string }[], page: number, size: number, totalCount: number, totalPages: number }>}
 * @throws 403 FORBIDDEN(현재 소속 없음)
 */
export async function getMyConsultations(params) {
  const response = await client.get("/employees/me/consultations", { params });
  return response.data.data;
}
