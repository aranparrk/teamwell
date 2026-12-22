// 임시 데이터(합성 값). API-EMP-002 응답의 data.items 모양과 같다.
// TODO(#94): 서버 API가 연결되면 이 파일을 지운다.
export const EXAM_ASSIGNMENT_MOCKS = [
  {
    assignmentId: 12,
    examYear: 2026,
    examType: "REGULAR",
    roundNo: 1,
    scheduledOn: "2026-12-28",
    dueOn: "2026-12-31",
    reportedExamOn: null,
    attendanceStatus: "NOT_EXAMINED",
    completedAt: null,
  },
  {
    assignmentId: 8,
    examYear: 2025,
    examType: "REGULAR",
    roundNo: 1,
    scheduledOn: "2025-09-12",
    dueOn: "2025-12-31",
    reportedExamOn: "2025-09-12",
    attendanceStatus: "COMPLETED",
    completedAt: "2025-09-20T01:00:00Z",
  },
  {
    assignmentId: 3,
    examYear: 2024,
    examType: "REGULAR",
    roundNo: 1,
    scheduledOn: "2024-10-04",
    dueOn: "2024-12-31",
    reportedExamOn: "2024-10-04",
    attendanceStatus: "COMPLETED",
    completedAt: "2024-10-11T02:30:00Z",
  },
];
