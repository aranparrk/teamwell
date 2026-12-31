import client from "./client";

export async function changeAccountRole(accountId, role) {
  const response = await client.patch(`/accounts/${accountId}/role`, { role });
  return response.data.data;
}

/** 마지막 인사 담당자 권한을 같은 기업 임직원에게 이관한다(API-CORP-011). */
export async function transferCompanyAdmin(accountId) {
  const response = await client.post(`/accounts/${accountId}/admin-transfer`);
  return response.data.data;
}
