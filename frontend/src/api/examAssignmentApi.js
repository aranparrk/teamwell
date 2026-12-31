import client from "./client";

/** 기업 정기검진 대상 목록(API-CORP-013). */
export async function getCorpExamAssignments(params = {}) {
  const response = await client.get("/exam-assignments", { params });
  return response.data.data;
}

/** 올해 재직 임직원에게 정기검진 대상을 지정(API-CORP-014). */
export async function assignRegularExamTargets(request) {
  const response = await client.post("/exam-assignments", request);
  return response.data.data;
}

/** 직원별 정기검진 마감일 변경(API-CORP-015). */
export async function patchExamAssignmentDueDate(assignmentId, dueOn) {
  const response = await client.patch(`/exam-assignments/${assignmentId}`, {
    dueOn,
  });
  return response.data.data;
}

/** 정기검진 수검 상태를 확정(API-CORP-017). */
export async function confirmExamAttendance(assignmentId, attendanceStatus) {
  const response = await client.patch(
    `/exam-assignments/${assignmentId}/attendance`,
    { attendanceStatus },
  );
  return response.data.data;
}

/** 현재 검색 조건에 맞는 정기검진 현황 엑셀을 내려받는다(API-CORP-021). */
export async function downloadCorpExamAssignments(params = {}) {
  const response = await client.get("/exam-assignments/export", {
    params,
    responseType: "blob",
  });
  return response.data;
}

/** 검진 연도의 정기검진 대상 마감일을 일괄 변경한다(API-CORP-022). */
export async function patchCorpExamAssignmentDueDates(request) {
  const response = await client.patch("/exam-assignments/due-date", request);
  return response.data.data;
}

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

/**
 * 내 검진 일정 상세 조회(API-EMP-003).
 * @param {number | string} assignmentId
 * @throws 404 RESOURCE_NOT_FOUND(없거나 다른 사람의 일정)
 */
export async function getExamAssignment(assignmentId) {
  const response = await client.get(
    `/employees/me/exam-assignments/${assignmentId}`,
  );
  return response.data.data;
}

/**
 * 검진일 신고(API-EMP-004). 성공하면 수검 확인 대기(PENDING_CONFIRMATION)로 바뀐다.
 * @param {number | string} assignmentId
 * @param {string} examinedOn "YYYY-MM-DD", 오늘 또는 지난 날짜
 * @returns {Promise<{ assignmentId: number, reportedExamOn: string, attendanceStatus: string }>}
 * @throws 400 VALIDATION_FAILED, 404 RESOURCE_NOT_FOUND, 409 INVALID_STATE(이미 완료·제외된 일정)
 */
export async function reportExamDate(assignmentId, examinedOn) {
  const response = await client.patch(
    `/employees/me/exam-assignments/${assignmentId}/reported-date`,
    { examinedOn },
  );
  return response.data.data;
}
