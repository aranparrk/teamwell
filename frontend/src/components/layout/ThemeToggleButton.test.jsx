import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it } from "vitest";
import ThemeProvider from "../../theme/ThemeProvider";
import ThemeToggleButton from "./ThemeToggleButton";

describe("ThemeToggleButton", () => {
  beforeEach(() => {
    // 테마는 html 태그에 남으므로 테스트마다 라이트모드에서 시작한다.
    delete document.documentElement.dataset.theme;
    localStorage.clear();
  });

  it("UT-FE-COMMON-015 버튼을 누르면 다크모드로 바뀌고, 다시 누르면 라이트모드로 돌아온다", async () => {
    const user = userEvent.setup();
    render(
      <ThemeProvider>
        <ThemeToggleButton />
      </ThemeProvider>,
    );

    await user.click(screen.getByRole("button", { name: "다크모드로 전환" }));

    expect(document.documentElement.dataset.theme).toBe("dark");
    // 새로고침해도 유지되도록 브라우저에도 저장한다.
    expect(localStorage.getItem("teamwell-theme")).toBe("dark");

    await user.click(screen.getByRole("button", { name: "라이트모드로 전환" }));

    expect(document.documentElement.dataset.theme).toBe("light");
    expect(localStorage.getItem("teamwell-theme")).toBe("light");
  });
});
