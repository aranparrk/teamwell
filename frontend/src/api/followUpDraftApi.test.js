import { AxiosError } from "axios";
import { beforeEach, describe, expect, it } from "vitest";
import client from "./client";
import {
  createFollowUpDraft,
  getFollowUpDraft,
  getFollowUpDrafts,
  sendFollowUpGuidance,
  updateFollowUpDraft,
} from "./followUpDraftApi";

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

describe("안내 초안 API 함수", () => {
  beforeEach(() => {
    client.defaults.adapter = undefined;
  });

  it("UT-FE-HEALTH-053 초안 만들기는 사후관리 번호 주소로 POST하고 data를 꺼내 준다", async () => {
    const calls = mockServer(() => ({
      status: 201,
      data: { data: { draftId: 1001, generatedBody: "예시 안내문" } },
    }));

    const result = await createFollowUpDraft(901);

    expect(result).toEqual({ draftId: 1001, generatedBody: "예시 안내문" });
    expect(calls[0].method).toBe("post");
    expect(calls[0].url).toBe("/follow-up-cases/901/drafts");
  });

  it("UT-FE-HEALTH-054 초안 목록은 값이 있는 조건만 쿼리로 보내고 false도 보낸다", async () => {
    const calls = mockServer(() => ({
      status: 200,
      data: {
        data: { items: [], page: 0, size: 10, totalCount: 0, totalPages: 0 },
      },
    }));

    await getFollowUpDrafts({
      unsent: true,
      caseId: undefined,
      page: 0,
      size: "",
    });
    await getFollowUpDrafts({ unsent: false });
    await getFollowUpDraft(1001);

    expect(calls[0].method).toBe("get");
    expect(calls[0].url).toBe("/follow-up-drafts");
    expect(calls[0].params).toEqual({ unsent: true, page: 0 });
    expect(calls[1].params).toEqual({ unsent: false });
    expect(calls[2].url).toBe("/follow-up-drafts/1001");
  });

  it("UT-FE-HEALTH-055 초안 저장은 보낸 칸만 PATCH 본문에 담고 null은 null로 보낸다", async () => {
    const calls = mockServer(() => ({
      status: 200,
      data: { data: { draftId: 1001, editedBody: null, reviewedAt: null } },
    }));

    await updateFollowUpDraft(1001, { editedBody: "수정한 글" });
    await updateFollowUpDraft(1001, { reviewCompleted: true });
    await updateFollowUpDraft(1001, {
      editedBody: null,
      reviewCompleted: undefined,
    });

    expect(calls[0].method).toBe("patch");
    expect(calls[0].url).toBe("/follow-up-drafts/1001");
    expect(JSON.parse(calls[0].data)).toEqual({ editedBody: "수정한 글" });
    expect(JSON.parse(calls[1].data)).toEqual({ reviewCompleted: true });
    expect(JSON.parse(calls[2].data)).toEqual({ editedBody: null });
  });

  it("UT-FE-HEALTH-056 안내 발송은 사후관리 번호 주소로 초안·제목·병원 검사 여부를 POST한다", async () => {
    const calls = mockServer(() => ({
      status: 201,
      data: {
        data: {
          notificationId: 1101,
          deliveryStatus: "SENT",
          caseStatus: "IN_PROGRESS",
          additionalExam: null,
        },
      },
    }));

    const result = await sendFollowUpGuidance(901, {
      draftId: 1001,
      title: "건강검진 사후관리 안내",
      needsAdditionalExam: true,
    });

    expect(result.deliveryStatus).toBe("SENT");
    expect(calls[0].method).toBe("post");
    expect(calls[0].url).toBe("/follow-up-cases/901/guidances");
    expect(JSON.parse(calls[0].data)).toEqual({
      draftId: 1001,
      title: "건강검진 사후관리 안내",
      needsAdditionalExam: true,
    });
  });
});
