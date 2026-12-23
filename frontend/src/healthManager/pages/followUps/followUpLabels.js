// 사후관리 화면에서 쓰는 서버 코드 → 화면 글자. 값은 API-HEALTH 명세 008·009와 같다.

export const DELIVERY_STATUSES = {
  SENT: "발송 성공",
  FAILED: "발송 실패",
};

// 지정 사유 최대 글자 수(서버 제한과 같다)
export const DESIGNATION_REASON_MAX_LENGTH = 500;
