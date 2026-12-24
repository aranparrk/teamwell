import { describe, expect, it } from "vitest";
import {
  MAX_FILE_SIZE_BYTES,
  formatFileSize,
  getFileError,
} from "./submissionFile";

const pdf = (size) => ({ type: "application/pdf", size });

describe("getFileError", () => {
  it("UT-FE-EMP-014 10MB까지 받고 1바이트라도 넘으면 막는다", () => {
    expect(getFileError(pdf(MAX_FILE_SIZE_BYTES))).toBeNull();
    expect(getFileError(pdf(MAX_FILE_SIZE_BYTES + 1))).toBe(
      "10MB 이하 파일만 올릴 수 있어요.",
    );
  });

  it("UT-FE-EMP-015 파일이 없거나 비었거나 PDF가 아니면 막는다", () => {
    expect(getFileError(null)).toBe("PDF 파일을 선택해 주세요.");
    expect(getFileError(pdf(0))).toMatch("빈 파일");
    expect(getFileError({ type: "image/png", size: 10 })).toBe(
      "PDF 파일만 올릴 수 있어요.",
    );
  });
});

describe("formatFileSize", () => {
  it("UT-FE-EMP-016 크기에 맞는 단위로 보여 준다", () => {
    expect(formatFileSize(1024 * 1024 * 1.5)).toBe("1.5MB");
    expect(formatFileSize(2048)).toBe("2KB");
    expect(formatFileSize(10)).toBe("1KB");
  });
});
