import client from "./client";

/**
 * 상담 일정 등록(API-HEALTH-020, POST /api/v1/follow-up-cases/{caseId}/consultations).
 * 등록하면 직원에게 상담 알림이 바로 간다. 알림이 실패해도 상담은 남는다.
 * @param {number} caseId
 * @param {{ scheduledAt: string, location: string }} body 시각은 시간대가 포함된 ISO 8601, 장소는 최대 200자
 * @returns {Promise<{ consultationId: number, caseId: number, scheduledAt: string, location: string, notificationId: number, deliveryStatus: "SENT" | "FAILED" }>}
 * @throws 400 VALIDATION_FAILED, 403 FORBIDDEN(다른 보건 담당자가 있는데 본인 건), 404 RESOURCE_NOT_FOUND, 409 INVALID_STATE(관리 중이 아님)
 */
export async function createConsultation(caseId, body) {
  const response = await client.post(
    `/follow-up-cases/${caseId}/consultations`,
    body,
  );
  return response.data.data;
}

/**
 * 상담 완료·취소(API-HEALTH-021, PATCH /api/v1/follow-up-consultations/{consultationId}). 되돌릴 수 없다.
 * @param {number} consultationId
 * @param {{ status: "COMPLETED" | "CANCELED", memo?: string }} body 완료할 때 메모 필수, 최대 500자
 * @returns {Promise<{ consultationId: number, status: string, memo: string|null, completedAt: string|null, canceledAt: string|null }>}
 * @throws 400 VALIDATION_FAILED, 403 FORBIDDEN(다른 보건 담당자가 있는데 본인 건), 404 RESOURCE_NOT_FOUND, 409 INVALID_STATE(이미 닫힌 상담)
 */
export async function updateConsultation(consultationId, body) {
  const response = await client.patch(
    `/follow-up-consultations/${consultationId}`,
    body,
  );
  return response.data.data;
}
