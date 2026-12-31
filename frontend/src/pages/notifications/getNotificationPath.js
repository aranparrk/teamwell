/**
 * 알림을 눌렀을 때 갈 화면. 알림을 받는 사람은 항상 직원 본인이라 모두 "내 건강"(/me) 아래로 간다.
 * @param {{ notificationId: number, type: string, examAssignmentId: number | null }} notification
 * @returns {string}
 */
export function getNotificationPath({
  notificationId,
  type,
  examAssignmentId,
}) {
  switch (type) {
    case "EXAM_REJECTED":
      // 반려 사유와 다시 제출하기가 있는 제출 이력으로 간다.
      return `/me/exams/${examAssignmentId}/submissions`;
    case "FOLLOW_UP_GUIDANCE":
      return `/me/guidance/${notificationId}`;
    case "CONSULTATION_SCHEDULE":
      // 상담 일정은 안내 상세 안에 있는데, 이 알림에는 안내 번호가 없어 목록으로 보낸다.
      return "/me/guidance";
    default:
      // 검진 일정·독려는 검진 일정이 있는 나의 건강 홈으로 간다.
      return "/me";
  }
}
