import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  downloadEmployeeExcelTemplate,
  registerEmployeesFromExcel,
  validateEmployeeExcel,
} from "../../api/employeeApi";
import EmployeeExcelUploadPage from "./EmployeeExcelUploadPage";

vi.mock("../../api/employeeApi", () => ({
  downloadEmployeeExcelTemplate: vi.fn(),
  registerEmployeesFromExcel: vi.fn(),
  validateEmployeeExcel: vi.fn(),
}));

beforeEach(() => {
  vi.mocked(downloadEmployeeExcelTemplate).mockReset();
  vi.mocked(registerEmployeesFromExcel).mockReset();
  vi.mocked(validateEmployeeExcel).mockReset();
});

describe("임직원 엑셀 일괄 등록", () => {
  it("UT-FE-CORP-032 오류 행을 확인한 뒤 정상 행만 등록한다", async () => {
    const userFile = new File(["workbook"], "employees.xlsx", {
      type: "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    });
    vi.mocked(validateEmployeeExcel).mockResolvedValue({
      totalRows: 2,
      validCount: 1,
      errorCount: 1,
      validRows: [
        {
          rowNumber: 2,
          employeeNo: "E0002",
          name: "홍길동",
        },
      ],
      errorRows: [
        {
          rowNumber: 3,
          employeeNo: "E0003",
          errors: [{ field: "birthDate", reason: "날짜 형식 오류" }],
        },
      ],
    });
    vi.mocked(registerEmployeesFromExcel).mockResolvedValue({
      registeredCount: 1,
      errorCount: 1,
      errorRows: [],
    });
    render(
      <MemoryRouter>
        <EmployeeExcelUploadPage />
      </MemoryRouter>,
    );

    fireEvent.change(screen.getByLabelText("임직원 엑셀 파일"), {
      target: { files: [userFile] },
    });
    fireEvent.click(screen.getByRole("button", { name: "등록 전 검증" }));

    expect(
      await screen.findByText("3행 (E0003): birthDate - 날짜 형식 오류"),
    ).toBeInTheDocument();
    expect(screen.getByText("2행: 홍길동 (E0002)")).toBeInTheDocument();
    expect(validateEmployeeExcel).toHaveBeenCalledWith(userFile);
    fireEvent.click(screen.getByRole("button", { name: "정상 행 등록" }));

    await waitFor(() => {
      expect(registerEmployeesFromExcel).toHaveBeenCalledWith(userFile);
    });
    expect(
      await screen.findByText(/임직원 1명을 등록했습니다/),
    ).toBeInTheDocument();
  });
});
