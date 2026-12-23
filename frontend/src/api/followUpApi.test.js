import { AxiosError } from "axios";
import { beforeEach, describe, expect, it } from "vitest";
import client from "./client";
import { getErrorCode, getErrorMessage } from "./errorMessage";
import {
  closeFollowUpCase,
  createFollowUpCase,
  getFollowUpCandidates,
  getFollowUpCase,
  getFollowUpCases,
} from "./followUpApi";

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

const emptyPage = {
  items: [],
  page: 0,
  size: 10,
  totalCount: 0,
  totalPages: 0,
};

describe("사후관리 API 함수", () => {
  beforeEach(() => {
    client.defaults.adapter = undefined;
  });

  it("UT-FE-HEALTH-028 후보 목록은 값이 있는 조건만 쿼리로 보내고 data를 꺼내 준다", async () => {
    const calls = mockServer(() => ({
      status: 200,
      data: { data: emptyPage },
    }));

    const result = await getFollowUpCandidates({
      examYear: 2026,
      page: 0,
      size: "",
      unused: undefined,
    });

    expect(result).toEqual(emptyPage);
    expect(calls[0].method).toBe("get");
    expect(calls[0].url).toBe("/follow-up-candidates");
    expect(calls[0].params).toEqual({ examYear: 2026, page: 0 });
  });

  it("UT-FE-HEALTH-029 대상 지정은 결과지 번호와 사유를 POST로 보내고 data를 꺼내 준다", async () => {
    const calls = mockServer(() => ({
      status: 201,
      data: {
        data: {
          caseId: 901,
          status: "PENDING",
          designatedAt: "2026-12-17T05:20:00Z",
        },
      },
    }));

    const result = await createFollowUpCase({
      submissionId: 501,
      designationReason: "공복혈당 질환의심 판정",
    });

    expect(result.caseId).toBe(901);
    expect(calls[0].method).toBe("post");
    expect(calls[0].url).toBe("/follow-up-cases");
    expect(JSON.parse(calls[0].data)).toEqual({
      submissionId: 501,
      designationReason: "공복혈당 질환의심 판정",
    });
  });

  it("UT-FE-HEALTH-030 대상 목록은 상태·판정·검색어·쪽 조건을 쿼리로 보낸다", async () => {
    const calls = mockServer(() => ({
      status: 200,
      data: {
        data: {
          counts: { pending: 1, inProgress: 2, completed: 3 },
          ...emptyPage,
        },
      },
    }));

    const result = await getFollowUpCases({
      status: "IN_PROGRESS",
      judgment: "",
      keyword: "홍길동",
      examYear: 2026,
      page: 1,
      size: 10,
    });

    expect(result.counts.inProgress).toBe(2);
    expect(calls[0].url).toBe("/follow-up-cases");
    expect(calls[0].params).toEqual({
      status: "IN_PROGRESS",
      keyword: "홍길동",
      examYear: 2026,
      page: 1,
      size: 10,
    });
  });

  it("UT-FE-HEALTH-031 상세는 사후관리 번호 주소로 부르고 data를 꺼내 준다", async () => {
    const calls = mockServer(() => ({
      status: 200,
      data: { data: { caseId: 901, status: "IN_PROGRESS" } },
    }));

    const result = await getFollowUpCase(901);

    expect(result).toEqual({ caseId: 901, status: "IN_PROGRESS" });
    expect(calls[0].url).toBe("/follow-up-cases/901");
  });

  it("UT-FE-HEALTH-032 이미 지정된 건이면 오류 코드와 서버 문구를 그대로 읽을 수 있다", async () => {
    mockServer(() => ({
      status: 409,
      data: {
        error: {
          code: "DUPLICATE_RESOURCE",
          message: "이미 사후관리 대상으로 지정된 검진 건입니다.",
        },
      },
    }));

    const error = await createFollowUpCase({
      submissionId: 501,
      designationReason: "사유",
    }).catch((caught) => caught);

    expect(getErrorCode(error)).toBe("DUPLICATE_RESOURCE");
    expect(getErrorMessage(error)).toBe(
      "이미 사후관리 대상으로 지정된 검진 건입니다.",
    );
  });
});

describe("사후관리 관리 완료·지정 취소 API", () => {
  it("UT-FE-HEALTH-086 PATCH로 상태와 메모를 보내고 data를 벗겨 돌려준다", async () => {
    const calls = mockServer(() => ({
      status: 200,
      data: {
        data: {
          caseId: 901,
          status: "COMPLETED",
          closureReason: "CONFIRMED",
          completedAt: "2027-01-20T01:00:00Z",
          canceledAt: null,
        },
      },
    }));

    const result = await closeFollowUpCase(901, {
      status: "COMPLETED",
      closureNote: "확인함",
    });

    expect(result.status).toBe("COMPLETED");
    expect(calls[0].method).toBe("patch");
    expect(calls[0].url).toBe("/follow-up-cases/901");
    expect(JSON.parse(calls[0].data)).toEqual({
      status: "COMPLETED",
      closureNote: "확인함",
    });
  });

  it("UT-FE-HEALTH-087 이미 처리된 건이면 오류 코드와 서버 문구를 그대로 읽을 수 있다", async () => {
    mockServer(() => ({
      status: 409,
      data: {
        error: { code: "INVALID_STATE", message: "새로고침해 주세요." },
      },
    }));

    const error = await closeFollowUpCase(901, { status: "CANCELED" }).catch(
      (caught) => caught,
    );

    expect(getErrorCode(error)).toBe("INVALID_STATE");
    expect(getErrorMessage(error)).toBe("새로고침해 주세요.");
  });
});
