import client from "./client";

/**
 * 운영 대시보드 지표 조회(API-OPS-001).
 * @returns {Promise<{ totalCompanies: number, pendingCompanies: number, actionRequiredCompanies: number }>}
 */
export async function getDashboardMetrics() {
  const response = await client.get("/ops/dashboard/metrics");
  return response.data.data;
}

/**
 * 최근 6개월 누적 가입자 수 조회(API-OPS-002). 오래된 달이 먼저 오고 마지막이 이번 달이다.
 * @returns {Promise<{ yearMonth: string, registeredAccountCount: number }[]>}
 */
export async function getUsageTrends() {
  const response = await client.get("/ops/dashboard/usage-trends");
  return response.data.data;
}

/**
 * 최근 등록 기업 조회(API-OPS-003). 최대 5개이고 가입을 완료한 기업은 invitationStatus가 null이다.
 * @returns {Promise<{ companyId: number, companyName: string, createdAt: string, invitationStatus: string | null, signupStatus: string }[]>}
 */
export async function getRecentCompanies() {
  const response = await client.get("/ops/dashboard/recent-companies");
  return response.data.data;
}
