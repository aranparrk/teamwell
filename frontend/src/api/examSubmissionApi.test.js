import { AxiosError } from "axios";
import { beforeEach, describe, expect, it } from "vitest";
import client from "./client";
import { getErrorMessage } from "./errorMessage";
import {
  getExamSubmission,
  getExamSubmissionPdf,
  getExamSubmissions,
  reviewExamSubmission,
} from "./examSubmissionApi";

// 실제 서버 대신 요청을 기록하고 정해 둔 응답을 돌려주는 가짜 adapter
function mockServer(respond) {
  const calls = [];
  client.defaults.adapter = async (config) => {
    calls.push(config);
    const { status, data, headers = {} } = respond(config);
    const response = { status, data, headers, config, statusText: "" };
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

describe("검진 결과 API 함수", () => {
  beforeEach(() => {
    client.defaults.adapter = undefined;
  });

  it("UT-FE-HEALTH-001 목록은 값이 있는 조건만 쿼리로 보내고 data를 꺼내 준다", async () => {
    const calls = mockServer(() => ({
      status: 200,
      data: {
        data: { items: [], page: 0, size: 10, totalCount: 0, totalPages: 0 },
      },
    }));

    const result = await getExamSubmissions({
      examYear: 2026,
      examType: "",
      reviewStatus: "APPROVED",
      needsCheck: undefined,
      keyword: "",
      page: 0,
      size: 10,
      sort: "submittedAt,desc",
    });

    expect(result.totalCount).toBe(0);
    expect(calls[0].url).toBe("/exam-submissions");
    expect(calls[0].params).toEqual({
      examYear: 2026,
      reviewStatus: "APPROVED",
      page: 0,
      size: 10,
      sort: "submittedAt,desc",
    });
  });

  it("UT-FE-HEALTH-002 상세는 결과지 번호 주소를 부르고 data를 꺼내 준다", async () => {
    const calls = mockServer(() => ({
      status: 200,
      data: { data: { submissionId: 501 } },
    }));

    const detail = await getExamSubmission(501);

    expect(detail.submissionId).toBe(501);
    expect(calls[0].url).toBe("/exam-submissions/501");
  });

  it("UT-FE-HEALTH-003 PDF는 파일로 받고 한글 파일명을 풀어서 돌려준다", async () => {
    const calls = mockServer(() => ({
      status: 200,
      data: new Blob(["%PDF"], { type: "application/pdf" }),
      headers: {
        "content-disposition": `attachment; filename*=UTF-8''${encodeURIComponent("검진결과.pdf")}`,
      },
    }));

    const { blob, filename } = await getExamSubmissionPdf(501, true);

    expect(blob).toBeInstanceOf(Blob);
    expect(filename).toBe("검진결과.pdf");
    expect(calls[0].url).toBe("/exam-submissions/501/pdf");
    expect(calls[0].params).toEqual({ download: true });
    expect(calls[0].responseType).toBe("blob");
  });

  it("UT-FE-HEALTH-004 PDF 요청이 실패하면 Blob 오류 본문을 풀어서 서버 문구를 읽을 수 있다", async () => {
    mockServer(() => ({
      status: 500,
      data: new Blob(
        [
          JSON.stringify({
            error: {
              code: "INTERNAL_ERROR",
              message: "PDF 파일을 불러오지 못했습니다.",
            },
          }),
        ],
        { type: "application/json" },
      ),
    }));

    const error = await getExamSubmissionPdf(501).catch((caught) => caught);

    expect(getErrorMessage(error)).toBe("PDF 파일을 불러오지 못했습니다.");
  });

  it("UT-FE-HEALTH-013 검수 처리는 POST로 보내고 data를 꺼내 준다", async () => {
    const calls = mockServer(() => ({
      status: 201,
      data: {
        data: {
          reviewId: 701,
          submissionId: 501,
          action: "REJECTED",
          reviewStatus: "REJECTED",
          notificationId: 801,
          deliveryStatus: "SENT",
        },
      },
    }));

    const result = await reviewExamSubmission(501, {
      action: "REJECTED",
      reason: "쪽 누락",
    });

    expect(calls[0].method).toBe("post");
    expect(calls[0].url).toBe("/exam-submissions/501/reviews");
    expect(JSON.parse(calls[0].data)).toEqual({
      action: "REJECTED",
      reason: "쪽 누락",
    });
    expect(result.reviewStatus).toBe("REJECTED");
    expect(result.deliveryStatus).toBe("SENT");
  });

  it("UT-FE-HEALTH-014 검수 처리가 409이면 서버가 준 한국어 문구를 읽을 수 있게 그대로 던진다", async () => {
    mockServer(() => ({
      status: 409,
      data: {
        error: { code: "INVALID_STATE", message: "이미 처리된 결과지예요." },
      },
    }));

    const error = await reviewExamSubmission(501, {
      action: "APPROVED",
    }).catch((caught) => caught);

    expect(getErrorMessage(error)).toBe("이미 처리된 결과지예요.");
  });
});
