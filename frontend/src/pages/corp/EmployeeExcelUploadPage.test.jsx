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
      totalCount: 2,
      validCount: 1,
      invalidCount: 1,
      errors: [
        {
          rowNumber: 3,
          field: "birthDate",
          code: "VALIDATION_FAILED",
          message: "날짜 형식 오류",
        },
      ],
    });
    vi.mocked(registerEmployeesFromExcel).mockResolvedValue({
      totalCount: 2,
      successCount: 1,
      failureCount: 1,
      errors: [],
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
      await screen.findByText("3행: birthDate - 날짜 형식 오류"),
    ).toBeInTheDocument();
    expect(validateEmployeeExcel).toHaveBeenCalledWith(userFile);
    fireEvent.click(screen.getByRole("button", { name: "정상 행 등록" }));

    await waitFor(() => {
      expect(registerEmployeesFromExcel).toHaveBeenCalledWith(userFile);
    });
    expect(
      await screen.findByText(/임직원 1명을 등록했습니다/),
    ).toBeInTheDocument();
  });

  it("UT-FE-CORP-034 등록 성공 인원이 0명이면 성공 안내를 표시하지 않는다", async () => {
    const userFile = new File(["workbook"], "employees.xlsx");
    vi.mocked(validateEmployeeExcel).mockResolvedValue({
      totalCount: 1,
      validCount: 1,
      invalidCount: 0,
      errors: [],
    });
    vi.mocked(registerEmployeesFromExcel).mockResolvedValue({
      totalCount: 1,
      successCount: 0,
      failureCount: 1,
      errors: [
        {
          rowNumber: 2,
          field: "employeeNo",
          code: "DUPLICATE_EMPLOYEE_NO",
          message: "등록 직전에 이미 사용된 사번입니다.",
        },
      ],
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
    fireEvent.click(
      await screen.findByRole("button", { name: "정상 행 등록" }),
    );

    expect(
      await screen.findByText(
        "등록된 임직원이 없습니다. 오류 행 1건을 확인해 주세요.",
      ),
    ).toBeInTheDocument();
    expect(screen.queryByText(/명을 등록했습니다/)).not.toBeInTheDocument();
    expect(
      screen.getByText("2행: employeeNo - 등록 직전에 이미 사용된 사번입니다."),
    ).toBeInTheDocument();
  });
});
