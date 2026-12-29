import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { describe, expect, it } from "vitest";
import PageHeader from "../components/layout/PageHeader";
import { usePageBreadcrumbs } from "./usePageBreadcrumbs";

function ListPage() {
  return (
    <PageHeader
      title="임직원 관리"
      breadcrumbs={usePageBreadcrumbs("임직원 관리")}
    />
  );
}

function DetailPage() {
  return (
    <PageHeader
      title="임직원 상세"
      breadcrumbs={usePageBreadcrumbs("임직원 상세", [
        { label: "임직원 관리" },
      ])}
    />
  );
}

function renderAt(path) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/corp/employees" element={<ListPage />} />
        <Route path="/corp/employees/:employeeId" element={<DetailPage />} />
      </Routes>
    </MemoryRouter>,
  );
}

describe("usePageBreadcrumbs", () => {
  it("UT-FE-COMMON-019 메뉴에서 바로 여는 화면에는 경로를 보여 주지 않는다", () => {
    renderAt("/corp/employees");

    expect(
      screen.getByRole("heading", { name: "임직원 관리" }),
    ).toBeInTheDocument();
    expect(screen.queryByRole("navigation")).not.toBeInTheDocument();
  });

  it("UT-FE-COMMON-020 상세 화면의 경로에서 목록 이름을 누르면 목록으로 간다", async () => {
    const user = userEvent.setup();
    renderAt("/corp/employees/1");

    await user.click(screen.getByRole("link", { name: "임직원 관리" }));

    expect(
      screen.getByRole("heading", { name: "임직원 관리" }),
    ).toBeInTheDocument();
  });
});
