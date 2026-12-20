import { describe, expect, it } from "vitest";
import {
  DEFAULT_ERROR_MESSAGE,
  getErrorCode,
  getErrorMessage,
  getFieldErrors,
} from "./errorMessage";

// 공통 오류 응답 모양(API 공통 설계 가이드 5장)으로 만든 가짜 오류
const validationError = {
  message: "Request failed with status code 400",
  response: {
    data: {
      error: {
        code: "VALIDATION_FAILED",
        message: "입력값을 확인해 주세요.",
        fieldErrors: [
          { field: "employeeNo", message: "사번을 입력해 주세요." },
        ],
      },
    },
  },
};

describe("공통 오류 응답 읽기", () => {
  it("UT-FE-COMMON-006 서버가 준 오류 코드와 한국어 문구, 칸별 오류를 꺼낸다", () => {
    expect(getErrorCode(validationError)).toBe("VALIDATION_FAILED");
    expect(getErrorMessage(validationError)).toBe("입력값을 확인해 주세요.");
    expect(getFieldErrors(validationError)).toEqual({
      employeeNo: "사번을 입력해 주세요.",
    });
  });

  it("UT-FE-COMMON-007 서버 응답이 없으면 영어 내부 문구 대신 기본 문구를 준다", () => {
    const networkError = { message: "Network Error" };

    expect(getErrorCode(networkError)).toBeNull();
    expect(getErrorMessage(networkError)).toBe(DEFAULT_ERROR_MESSAGE);
    expect(getFieldErrors(networkError)).toEqual({});
  });
});
