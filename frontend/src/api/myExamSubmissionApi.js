import client from "./client";

/**
 * 결과지 제출·재제출(API-EMP-005). PDF 1개(file)나 사진 여러 장(photos) 중 하나를 보낸다. 접수만 하고 끝나며, 결과지를 읽는 일은 그 뒤에 진행된다.
 * @param {number | string} assignmentId
 * @param {{ file?: File, photos?: File[], examinedOn?: string, consentPolicyVersion: string }} submission
 *   photos가 있으면 그 순서가 PDF의 쪽 순서가 되고 file은 보내지 않는다.
 *   사용자가 동의 팝업에서 동의한 뒤에만 부른다.
 * @returns {Promise<{ submissionId: number, assignmentId: number, originalFilename: string, fileSizeBytes: number, extractionStatus: string, submittedAt: string }>}
 * @throws 400 VALIDATION_FAILED, 404 RESOURCE_NOT_FOUND, 409 CONSENT_VERSION_MISMATCH·INVALID_STATE, 413, 415, 503
 */
export async function submitExamResult(
  assignmentId,
  { file, photos, examinedOn, consentPolicyVersion },
) {
  const form = new FormData();
  if (photos) {
    photos.forEach((photo) => form.append("photos", photo));
  } else {
    form.append("file", file);
  }
  form.append("consentAgreed", "true");
  form.append("consentPolicyVersion", consentPolicyVersion);
  if (examinedOn) form.append("examinedOn", examinedOn);

  const response = await client.post(
    `/employees/me/exam-assignments/${assignmentId}/submissions`,
    form,
  );
  return response.data.data;
}

/**
 * 제출 이력 조회(API-EMP-006). 최신순이다.
 * @param {number | string} assignmentId
 * @param {{ keyword?: string, page?: number, size?: number, sort?: string }} [params]
 * @returns {Promise<{ items: object[], page: number, size: number, totalCount: number, totalPages: number }>}
 * @throws 404 RESOURCE_NOT_FOUND(없거나 다른 사람의 일정)
 */
export async function getExamSubmissions(assignmentId, params) {
  const response = await client.get(
    `/employees/me/exam-assignments/${assignmentId}/submissions`,
    { params },
  );
  return response.data.data;
}

/**
 * 제출·추출·검수 상태 조회(API-EMP-007).
 * @param {number | string} submissionId
 * @returns {Promise<{ submissionId: number, extraction: object, review: object }>}
 * @throws 404 RESOURCE_NOT_FOUND(없거나 다른 사람의 제출)
 */
export async function getExamSubmissionStatus(submissionId) {
  const response = await client.get(
    `/employees/me/submissions/${submissionId}/status`,
  );
  return response.data.data;
}
