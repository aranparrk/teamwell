import client from "./client";

/**
 * 내 명부 정보(API-EMP-015). 이름·이메일·휴대전화·기업 이름은 getMe(API-AUTH-007)가 준다.
 * @returns {Promise<{ employeeNo: string, workEmail: string | null, birthDate: string | null, gender: "MALE" | "FEMALE" | null, department: string | null, jobTitle: string | null, joinedOn: string | null }>}
 * @throws 403 FORBIDDEN(현재 소속 없음)
 */
export async function getMyProfile() {
  const response = await client.get("/employees/me/profile");
  return response.data.data;
}
