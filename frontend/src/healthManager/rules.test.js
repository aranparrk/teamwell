import { describe, expect, it } from "vitest";
import { compareWithReference } from "./rules";

describe("compareWithReference", () => {
  it.each([
    ["120미만", 119, "IN_RANGE"],
    ["120미만", 120, "HIGH"],
    ["120 미만", 120, "HIGH"],
    ["100이하", 100, "IN_RANGE"],
    ["100 이하", 101, "HIGH"],
    ["60이상", 59, "LOW"],
    ["60 이상", 60, "IN_RANGE"],
    ["70~99", 69, "LOW"],
    ["70 ~ 99", 100, "HIGH"],
    ["음성", 1, "UNKNOWN"],
  ])("참고치 %s, 수치 %s이면 %s", (referenceRange, numericValue, expected) => {
    expect(compareWithReference({ numericValue, referenceRange })).toBe(
      expected,
    );
  });
});
