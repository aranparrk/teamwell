import { render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { beforeEach, describe, expect, it } from "vitest";
import ThemeProvider from "../theme/ThemeProvider";
import AuthLayout from "./AuthLayout";

describe("AuthLayout", () => {
  beforeEach(() => {
    // 테마는 html 태그에 남으므로 테스트마다 라이트모드에서 시작한다.
    delete document.documentElement.dataset.theme;
    localStorage.clear();
  });

  it("UT-FE-COMMON-016 로그인 전 화면 헤더에 다크모드 버튼이 보인다", () => {
    render(
      <ThemeProvider>
        <MemoryRouter>
          <AuthLayout title="로그인" />
        </MemoryRouter>
      </ThemeProvider>,
    );

    const header = screen.getByRole("banner", { name: "TeamWell" });
    expect(
      within(header).getByRole("button", { name: "다크모드로 전환" }),
    ).toBeInTheDocument();
  });
});
