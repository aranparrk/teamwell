import client from "./client";

/**
 * 결과 PDF 제출·재제출(API-EMP-005). 접수만 하고 끝나며, 결과지를 읽는 일은 그 뒤에 진행된다.
 * @param {number | string} assignmentId
 * @param {{ file: File, examinedOn?: string, consentPolicyVersion: string }} submission
 *   사용자가 동의 팝업에서 동의한 뒤에만 부른다.
 * @returns {Promise<{ submissionId: number, assignmentId: number, originalFilename: string, fileSizeBytes: number, extractionStatus: string, submittedAt: string }>}
 * @throws 400 VALIDATION_FAILED, 404 RESOURCE_NOT_FOUND, 409 CONSENT_VERSION_MISMATCH·INVALID_STATE, 413, 415, 503
 */
export async function submitExamResult(
  assignmentId,
  { file, examinedOn, consentPolicyVersion },
) {
  const form = new FormData();
  form.append("file", file);
  form.append("consentAgreed", "true");
  form.append("consentPolicyVersion", consentPolicyVersion);
  if (examinedOn) form.append("examinedOn", examinedOn);

  const response = await client.post(
    `/employees/me/exam-assignments/${assignmentId}/submissions`,
    form,
  );
  return response.data.data;
}
