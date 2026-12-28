import { afterEach, describe, expect, it } from "vitest";
import client from "./client";
import { submitExamResult } from "./myExamSubmissionApi";

const originalAdapter = client.defaults.adapter;
const file = new File(["%PDF-1.7"], "가짜.pdf", { type: "application/pdf" });

describe("submitExamResult", () => {
  afterEach(() => {
    client.defaults.adapter = originalAdapter;
  });

  function captureRequest() {
    const captured = {};
    client.defaults.adapter = async (config) => {
      captured.config = config;
      return {
        status: 202,
        statusText: "",
        headers: {},
        config,
        data: { data: { submissionId: 31 } },
      };
    };
    return captured;
  }

  it("UT-FE-EMP-012 파일과 동의 값을 폼으로 보내고 응답의 data를 꺼내 준다", async () => {
    const captured = captureRequest();

    const result = await submitExamResult(12, {
      file,
      examinedOn: "2026-12-15",
      consentPolicyVersion: "v0.1",
    });

    const { url, data } = captured.config;
    expect(url).toBe("/employees/me/exam-assignments/12/submissions");
    expect(data.get("file").name).toBe("가짜.pdf");
    expect(data.get("consentAgreed")).toBe("true");
    expect(data.get("consentPolicyVersion")).toBe("v0.1");
    expect(data.get("examinedOn")).toBe("2026-12-15");
    expect(result).toEqual({ submissionId: 31 });
  });

  it("UT-FE-EMP-013 검진일을 비우면 보내지 않는다", async () => {
    const captured = captureRequest();

    await submitExamResult(12, {
      file,
      examinedOn: "",
      consentPolicyVersion: "v0.1",
    });

    expect(captured.config.data.has("examinedOn")).toBe(false);
  });
  it("UT-FE-EMP-058 사진은 photos에 고른 순서대로 담고 file은 보내지 않는다", async () => {
    const captured = captureRequest();
    const photos = ["1.jpg", "2.png"].map((name) => new File(["x"], name));

    await submitExamResult(12, { photos, consentPolicyVersion: "v0.1" });

    const { data } = captured.config;
    expect(data.getAll("photos").map((photo) => photo.name)).toEqual([
      "1.jpg",
      "2.png",
    ]);
    expect(data.has("file")).toBe(false);
  });
});
