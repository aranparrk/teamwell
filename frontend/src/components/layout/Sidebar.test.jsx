import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { LayoutDashboard, Users } from "lucide-react";
import { describe, expect, it } from "vitest";
import Sidebar from "./Sidebar";

// 가짜 메뉴: 한 줄 메뉴 1개 + 하위 메뉴 묶음 1개
const ITEMS = [
  { label: "대시보드", href: "/corp", icon: LayoutDashboard },
  {
    label: "임직원 관리",
    icon: Users,
    children: [
      { label: "임직원 목록", href: "/corp/employees" },
      { label: "엑셀 일괄 등록", href: "/corp/employees/upload" },
    ],
  },
];

function renderSidebar(props) {
  return render(<Sidebar id="test-menu" items={ITEMS} {...props} />);
}

describe("사이드바 하위 메뉴", () => {
  it("UT-FE-COMMON-011 묶음을 누르면 하위 메뉴를 펼치고 다시 누르면 접는다", async () => {
    const user = userEvent.setup();
    renderSidebar({ activePath: "/corp" });
    const group = screen.getByRole("button", { name: /임직원 관리/ });

    expect(group).toHaveAttribute("aria-expanded", "false");
    expect(screen.queryByRole("link", { name: /임직원 목록/ })).toBeNull();

    await user.click(group);
    expect(group).toHaveAttribute("aria-expanded", "true");
    expect(screen.getByRole("link", { name: /임직원 목록/ })).toHaveAttribute(
      "href",
      "/corp/employees",
    );

    await user.click(group);
    expect(group).toHaveAttribute("aria-expanded", "false");
  });

  it("UT-FE-COMMON-012 현재 화면이 하위 메뉴에 있으면 그 묶음이 처음부터 펼쳐져 있다", () => {
    renderSidebar({ activePath: "/corp/employees" });

    expect(screen.getByRole("button", { name: /임직원 관리/ })).toHaveAttribute(
      "aria-expanded",
      "true",
    );
    expect(screen.getByRole("link", { name: /임직원 목록/ })).toHaveAttribute(
      "aria-current",
      "page",
    );
  });

  it("UT-FE-COMMON-013 검색하면 묶음이 펼쳐지고 이름이 맞는 하위 메뉴만 보인다", async () => {
    const user = userEvent.setup();
    renderSidebar({ activePath: "/corp" });

    await user.type(
      screen.getByRole("searchbox", { name: "메뉴 검색" }),
      "엑셀",
    );

    const nav = screen.getByRole("navigation", { name: "주 메뉴" });
    expect(
      within(nav).getByRole("link", { name: /엑셀 일괄 등록/ }),
    ).toBeInTheDocument();
    expect(within(nav).queryByRole("link", { name: /임직원 목록/ })).toBeNull();
  });

  it("UT-FE-COMMON-014 사이드바를 접으면 묶음 아이콘이 첫 하위 메뉴로 가는 링크가 된다", () => {
    renderSidebar({ activePath: "/corp/employees/upload", collapsed: true });

    const groupLink = screen.getByRole("link", { name: "임직원 관리" });
    expect(groupLink).toHaveAttribute("href", "/corp/employees");
    expect(groupLink).toHaveAttribute("aria-current", "page");
    expect(screen.queryByRole("button", { name: /임직원 관리/ })).toBeNull();
  });
});
