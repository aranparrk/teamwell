import { useAuth } from "../auth/AuthContext";

// 기업명을 모를 때(운영자, 또는 내 정보 API가 아직 없을 때) 맨 앞에 보여 줄 이름
const SERVICE_NAME = "TeamWell";

/**
 * 화면 위 경로(브레드크럼)를 만든다. 피그마처럼 "기업명 / 화면 제목" 순서다.
 * 기업명은 로그인한 계정의 소속 기업에서 가져오므로 화면에 직접 적지 않는다.
 *
 * @param {string} title 화면 제목(PageHeader title과 같은 값)
 * @param {{ label: string }[]} [middleItems] 상세 화면처럼 중간 단계가 있을 때 넣는다. 예: [{ label: "임직원 관리" }]
 * @returns {{ label: string }[]} PageHeader breadcrumbs에 그대로 넘기는 값
 */
export function usePageBreadcrumbs(title, middleItems = []) {
  const { account } = useAuth();
  // TODO(#55): 내 정보 API(API-AUTH-007)의 companyName을 account에 넣으면 기업명이 나온다. 그전까지는 TeamWell로 보인다.
  const companyName = account?.companyName ?? SERVICE_NAME;

  return [{ label: companyName }, ...middleItems, { label: title }];
}
