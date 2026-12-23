package com.teamwell.backend.notification;

/**
 * 저장된 알림을 직원에게 내보내는 곳. 실시간 알림(API-COMMON-003)이 생기면 구현만 바꾼다.
 * <p>
 * 알림은 부르기 전에 먼저 notifications에 저장돼 있어야 한다(BE-27).
 * 보내지 못한 것은 예외가 아니라 {@link DispatchResult#failed(String)}로 알린다.
 * 그래야 호출한 쪽이 "실패했다"는 기록을 남기고 상태 변경을 건너뛸 수 있다.
 */
public interface NotificationDispatcher {

    DispatchResult dispatch(Notification notification);
}
