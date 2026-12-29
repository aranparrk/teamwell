import client from "./client";

export async function getMyCompany() {
  const response = await client.get("/companies/me");
  return response.data.data;
}
