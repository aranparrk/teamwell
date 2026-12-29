import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getMyProfile } from "../../api/myProfileApi";
import EmployeeProfile from "./EmployeeProfile";

vi.mock("../../api/myProfileApi", () => ({ getMyProfile: vi.fn() }));

const PROFILE = {
  employeeNo: "TEST-0003",
  workEmail: "work1@teamwell.test",
  birthDate: "1995-01-03",
  gender: "FEMALE",
  department: "예시팀",
  jobTitle: "사원",
  joinedOn: "2023-01-03",
};

describe("EmployeeProfile", () => {
  beforeEach(() => {
    vi.mocked(getMyProfile).mockReset();
  });

  it("UT-FE-EMP-068 명부 7개 항목을 보여 주고 빈 항목은 등록되지 않음으로 보여 준다", async () => {
    vi.mocked(getMyProfile).mockResolvedValue({ ...PROFILE, jobTitle: null });
    render(<EmployeeProfile />);

    expect(await screen.findByText("TEST-0003")).toBeInTheDocument();
    expect(screen.getByText("work1@teamwell.test")).toBeInTheDocument();
    expect(screen.getByText("1995-01-03")).toBeInTheDocument();
    expect(screen.getByText("여성")).toBeInTheDocument();
    expect(screen.getByText("예시팀")).toBeInTheDocument();
    expect(screen.getByText("2023-01-03")).toBeInTheDocument();
    expect(screen.getAllByText("등록되지 않음")).toHaveLength(1);
  });

  it("UT-FE-EMP-069 조회에 실패하면 서버 문구를 보여 주고 다시 시도할 수 있다", async () => {
    vi.mocked(getMyProfile)
      .mockRejectedValueOnce({
        response: { data: { error: { message: "예시 오류 문구" } } },
      })
      .mockResolvedValueOnce(PROFILE);
    render(<EmployeeProfile />);

    expect(await screen.findByText("예시 오류 문구")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "다시 시도" }));
    expect(await screen.findByText("TEST-0003")).toBeInTheDocument();
  });
});
