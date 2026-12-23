import { AxiosError } from "axios";
import { beforeEach, describe, expect, it } from "vitest";
import client from "./client";
import {
  getFollowUpGuidance,
  getFollowUpGuidances,
  retryNotificationDelivery,
} from "./followUpGuidanceApi";

// 실제 서버 대신 요청을 기록하고 정해 둔 응답을 돌려주는 가짜 adapter
function mockServer(respond) {
  const calls = [];
  client.defaults.adapter = async (config) => {
    calls.push(config);
    const { status, data } = respond(config);
    const response = { status, data, headers: {}, config, statusText: "" };
    if (status >= 400) {
      throw new AxiosError(
        "요청 실패",
        "ERR_BAD_REQUEST",
        config,
        null,
        response,
      );
    }
    return response;
  };
  return calls;
}

describe("안내 발송 결과 API 함수", () => {
  beforeEach(() => {
    client.defaults.adapter = undefined;
  });

  it("UT-FE-HEALTH-090 안내 발송 목록은 값이 있는 조건만 쿼리로 보내고 false도 보내며 data를 꺼내 준다", async () => {
    const calls = mockServer(() => ({
      status: 200,
      data: {
        data: {
          counts: { sent: 0, read: 0, unread: 0, readRate: null },
          items: [],
          page: 0,
          size: 10,
          totalCount: 0,
          totalPages: 0,
        },
      },
    }));

    const result = await getFollowUpGuidances({
      from: "2026-12-01",
      to: "",
      readStatus: undefined,
      unreadOver7Days: false,
      keyword: "테스트",
      page: 0,
    });

    expect(result.counts.readRate).toBeNull();
    expect(calls[0].method).toBe("get");
    expect(calls[0].url).toBe("/follow-up-guidances");
    expect(calls[0].params).toEqual({
      from: "2026-12-01",
      unreadOver7Days: false,
      keyword: "테스트",
      page: 0,
    });
  });

  it("UT-FE-HEALTH-091 상세는 알림 번호 주소로 GET하고, 다시 보내기는 알림 번호의 발송 주소로 POST한다", async () => {
    const calls = mockServer((config) =>
      config.method === "post"
        ? {
            status: 201,
            data: {
              data: {
                deliveryStatus: "SENT",
                caseStatus: "IN_PROGRESS",
                additionalExam: null,
              },
            },
          }
        : { status: 200, data: { data: { notificationId: 1101 } } },
    );

    const detail = await getFollowUpGuidance(1101);
    const retried = await retryNotificationDelivery(1101, {
      needsAdditionalExam: true,
    });
    await retryNotificationDelivery(1102);

    expect(detail).toEqual({ notificationId: 1101 });
    expect(retried.deliveryStatus).toBe("SENT");
    expect(calls[0].method).toBe("get");
    expect(calls[0].url).toBe("/follow-up-guidances/1101");
    expect(calls[1].method).toBe("post");
    expect(calls[1].url).toBe("/notifications/1101/deliveries");
    expect(JSON.parse(calls[1].data)).toEqual({ needsAdditionalExam: true });
    expect(calls[2].url).toBe("/notifications/1102/deliveries");
    expect(calls[2].data).toBeUndefined();
  });
});
