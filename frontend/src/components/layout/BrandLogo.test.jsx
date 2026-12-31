import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { describe, expect, it } from "vitest";
import ThemeProvider from "../../theme/ThemeProvider";
import BrandLogo from "./BrandLogo";

describe("BrandLogo", () => {
  it("UT-FE-COMMON-017 헤더 로고를 누르면 첫 화면으로 이동한다", async () => {
    const user = userEvent.setup();
    render(
      <ThemeProvider>
        <MemoryRouter initialEntries={["/signup"]}>
          <Routes>
            <Route path="/" element={<p>첫 화면</p>} />
            <Route path="/signup" element={<BrandLogo />} />
          </Routes>
        </MemoryRouter>
      </ThemeProvider>,
    );

    await user.click(screen.getByRole("link", { name: "TeamWell" }));

    expect(screen.getByText("첫 화면")).toBeInTheDocument();
  });
});
