import { Client } from "@stomp/stompjs";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { setAccessToken } from "./accessToken";
import { connectNotifications } from "./notificationSocket";

// 실제로 연결하지 않고, 라이브러리에 넘긴 설정을 테스트가 직접 불러 본다.
vi.mock("@stomp/stompjs", () => ({
  Client: vi.fn(function FakeClient(config) {
    Object.assign(this, config, {
      activate: vi.fn(),
      deactivate: vi.fn(),
      subscribe: vi.fn(),
    });
  }),
}));

function connect() {
  const handlers = {
    onConnected: vi.fn(),
    onNotification: vi.fn(),
    beforeReconnect: vi.fn(async () => setAccessToken("새토큰(가짜)")),
  };
  const disconnect = connectNotifications(handlers);
  return { handlers, disconnect, client: Client.mock.instances[0] };
}

describe("connectNotifications", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    setAccessToken("처음토큰(가짜)");
  });

  it("UT-FE-COMMON-029 토큰은 주소가 아니라 연결 헤더에 담고, 다시 연결할 때는 갱신한 토큰을 쓴다", async () => {
    const { client, handlers } = connect();

    await client.beforeConnect();
    expect(client.brokerURL).toBe("ws://localhost:3000/ws");
    expect(client.connectHeaders.Authorization).toBe("Bearer 처음토큰(가짜)");
    expect(handlers.beforeReconnect).not.toHaveBeenCalled();

    await client.beforeConnect();
    expect(handlers.beforeReconnect).toHaveBeenCalledTimes(1);
    expect(client.connectHeaders.Authorization).toBe("Bearer 새토큰(가짜)");
  });

  it("UT-FE-COMMON-030 연결되면 본인 알림을 구독하고, 끝내면 연결을 닫는다", () => {
    const { client, handlers, disconnect } = connect();

    client.onConnect();
    expect(client.subscribe).toHaveBeenCalledWith(
      "/user/queue/notifications",
      expect.any(Function),
    );
    client.subscribe.mock.calls[0][1]({ body: '{"notificationId":11}' });
    expect(handlers.onNotification).toHaveBeenCalledWith({
      notificationId: 11,
    });
    expect(handlers.onConnected).toHaveBeenCalledTimes(1);

    disconnect();
    expect(client.deactivate).toHaveBeenCalledTimes(1);
  });
});
