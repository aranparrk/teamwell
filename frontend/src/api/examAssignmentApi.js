import { EXAM_ASSIGNMENT_MOCKS } from "./examAssignmentMock";

/**
 * 내 검진 일정 목록 조회(API-EMP-002, GET /api/v1/employees/me/exam-assignments).
 * TODO(#94): 서버 API가 준비되면 임시 데이터 대신 client.get("/employees/me/exam-assignments", { params })로 바꾼다.
 * 응답 모양은 API 명세서의 data와 같게 맞춰 두었다.
 * @returns {Promise<{ items: object[], page: number, size: number, totalCount: number, totalPages: number }>}
 */
export async function getExamAssignments() {
  return {
    items: EXAM_ASSIGNMENT_MOCKS,
    page: 0,
    size: 10,
    totalCount: EXAM_ASSIGNMENT_MOCKS.length,
    totalPages: 1,
  };
}
