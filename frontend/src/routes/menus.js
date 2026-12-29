import {
  Bell,
  Bot,
  Building2,
  ClipboardList,
  FileHeart,
  HeartPulse,
  House,
  KeyRound,
  LayoutDashboard,
  Mail,
  ShieldCheck,
  Stethoscope,
  Users,
} from "lucide-react";

// 사이드바 메뉴. label은 IA v0.4 3장 사용자별 메뉴 트리의 첫 단계(Depth 1)를 그대로 옮겼다.
// title은 화면 제목(PageHeader)이다. 피그마 화면 이름과 같게 둔다(예: 메뉴 "대시보드" → 제목 "기업 관리 대시보드").
// 주소(path)는 IA에 정해진 것이 없어 이 PR에서 정한 제안값이다. 바꾸면 AppRoutes.jsx도 함께 고친다.
// 하위 메뉴는 children으로 단다. 하위 메뉴가 있는 메뉴는 펼침 버튼이 되므로 자기 path를 두지 않는다.
//   예: { label: "임직원 관리", icon: Users, children: [{ label: "임직원 목록", path: "/corp/employees" }] }
export const MENUS = {
  ops: [
    {
      label: "대시보드",
      title: "서비스 운영 대시보드",
      path: "/ops",
      icon: LayoutDashboard,
    },
    {
      label: "기업 관리",
      icon: Building2,
      children: [
        { label: "기업 목록", path: "/ops/companies" },
        { label: "기업 등록", path: "/ops/companies/new" },
      ],
    },
  ],
  corp: [
    {
      label: "대시보드",
      title: "기업 관리 대시보드",
      path: "/corp",
      icon: LayoutDashboard,
    },
    { label: "임직원 관리", path: "/corp/employees", icon: Users },
    {
      label: "권한 관리",
      path: "/corp/roles",
      icon: ShieldCheck,
      implemented: true,
    },
    {
      label: "기업코드 관리",
      path: "/corp/company-code",
      icon: KeyRound,
      implemented: true,
    },
    {
      label: "건강검진 관리",
      path: "/corp/exams",
      icon: ClipboardList,
      implemented: true,
    },
    { label: "알림 관리", path: "/corp/notifications", icon: Bell },
  ],
  health: [
    { label: "보건관리 대시보드", path: "/health", icon: LayoutDashboard },
    { label: "건강검진 결과", path: "/health/exam-results", icon: FileHeart },
    {
      label: "사후관리 대상자",
      path: "/health/follow-up-cases",
      icon: Stethoscope,
    },
    { label: "AI 분석 및 검토", path: "/health/ai-reviews", icon: Bot },
    { label: "건강관리 안내", path: "/health/guidance", icon: Mail },
  ],
  me: [
    { label: "나의 건강 홈", path: "/me", icon: House },
    { label: "검진 결과 및 이력", path: "/me/exams", icon: HeartPulse },
    { label: "사후관리 안내", path: "/me/guidance", icon: Mail },
  ],
};

/** 하위 메뉴까지 펼친 화면 목록. 라우트와 현재 메뉴 찾기에 쓴다. */
export function flattenMenus(items) {
  return items.flatMap((item) => item.children ?? [item]);
}
