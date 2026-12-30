import client from "./client";

function withoutEmpty(params) {
  return Object.fromEntries(
    Object.entries(params).filter(
      ([, value]) => value !== undefined && value !== null && value !== "",
    ),
  );
}

/** 임직원 목록 조회(API-CORP-002). */
export async function getEmployees(params = {}) {
  const response = await client.get("/employees", {
    params: withoutEmpty(params),
  });
  return response.data.data;
}

/** 임직원 상세 조회(API-CORP-003). */
export async function getEmployee(employeeId) {
  const response = await client.get(`/employees/${employeeId}`);
  return response.data.data;
}

/** 임직원 개별 등록(API-CORP-004). */
export async function createEmployee(employee) {
  const response = await client.post("/employees", employee);
  return response.data.data;
}

/** 임직원 일괄 등록 양식 다운로드(API-CORP-007). */
export async function downloadEmployeeExcelTemplate() {
  const response = await client.get("/employees/excel/template", {
    responseType: "blob",
  });
  return response.data;
}

/** 임직원 엑셀 등록 전 행별 검증(API-CORP-009). */
export async function validateEmployeeExcel(file) {
  const formData = new FormData();
  formData.append("file", file);
  const response = await client.post("/employees/excel/validate", formData);
  return response.data.data;
}

/** 정상 행만 임직원으로 일괄 등록(API-CORP-008). */
export async function registerEmployeesFromExcel(file) {
  const formData = new FormData();
  formData.append("file", file);
  const response = await client.post("/employees/excel", formData);
  return response.data.data;
}

/** 입력한 항목만 임직원 명부에 반영(API-CORP-005). */
export async function patchEmployee(employeeId, employee) {
  const response = await client.patch(`/employees/${employeeId}`, employee);
  return response.data.data;
}

/** 임직원 퇴사 처리(API-CORP-006). */
export async function resignEmployee(employeeId, offboardingDate) {
  const response = await client.post(`/employees/${employeeId}/offboarding`, {
    offboardingDate,
  });
  return response.data.data;
}
