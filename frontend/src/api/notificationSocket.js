import { Client } from "@stomp/stompjs";
import { getAccessToken } from "./accessToken";

const MY_NOTIFICATIONS = "/user/queue/notifications";

/**
 * 새 알림을 바로 받도록 서버와 실시간 연결을 연다(API-COMMON-003). 끊기면 5초 뒤 다시 연결한다.
 * 서버는 Access Token이 만료되면 연결을 끊으므로, 다시 연결하기 전에 토큰을 갱신할 기회가 필요하다.
 *
 * @param {object} handlers
 * @param {() => void} handlers.onConnected 연결됐을 때. 끊긴 동안 놓친 알림을 여기서 다시 받는다.
 * @param {(notification: { notificationId: number, type: string, title: string }) => void} handlers.onNotification 새 알림이 왔을 때
 * @param {() => Promise<void>} handlers.beforeReconnect 다시 연결하기 직전. 실패해도 예외를 던지지 않아야 한다.
 * @returns {() => void} 연결을 끝내는 함수
 */
export function connectNotifications({
  onConnected,
  onNotification,
  beforeReconnect,
}) {
  const protocol = window.location.protocol === "https:" ? "wss:" : "ws:";
  let isFirstAttempt = true;

  const client = new Client({
    brokerURL: `${protocol}//${window.location.host}/ws`,
    reconnectDelay: 5000,
    beforeConnect: async () => {
      if (!isFirstAttempt) await beforeReconnect();
      isFirstAttempt = false;
      // 토큰은 주소가 아니라 연결 메시지의 헤더에 담는다. 주소는 서버 로그에 남는다(BE-27).
      client.connectHeaders = { Authorization: `Bearer ${getAccessToken()}` };
    },
    onConnect: () => {
      client.subscribe(MY_NOTIFICATIONS, (message) =>
        onNotification(JSON.parse(message.body)),
      );
      onConnected();
    },
  });
  client.activate();

  return () => {
    client.deactivate();
  };
}
