import client from "./client";

export async function changeAccountRole(accountId, role) {
  const response = await client.patch(`/accounts/${accountId}/role`, { role });
  return response.data.data;
}
