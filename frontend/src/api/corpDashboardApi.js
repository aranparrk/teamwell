import client from "./client";

/** 기업 인사 담당자 대시보드(API-CORP-001)를 불러온다. */
export async function getCorpDashboard() {
  const response = await client.get("/dashboards/corp");
  return response.data.data;
}
