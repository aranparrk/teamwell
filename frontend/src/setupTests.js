// 화면 테스트에서 toBeInTheDocument() 같은 DOM 검사 문장을 쓸 수 있게 한다.
import "@testing-library/jest-dom/vitest";
import { cleanup } from "@testing-library/react";
import { afterEach } from "vitest";

// 테스트마다 그린 화면을 지워 서로 영향을 주지 않게 한다.
afterEach(() => {
  cleanup();
});
