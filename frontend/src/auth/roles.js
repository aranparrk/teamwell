/** 계정 역할. 서버 AccountRole과 같은 값이다. */
export const ROLES = {
  OPERATOR: "OPERATOR",
  COMPANY_ADMIN: "COMPANY_ADMIN",
  HEALTH_MANAGER: "HEALTH_MANAGER",
  EMPLOYEE: "EMPLOYEE",
};

/** 헤더에 보여 줄 역할 이름(업무 용어집 기준) */
export const ROLE_LABELS = {
  [ROLES.OPERATOR]: "운영자",
  [ROLES.COMPANY_ADMIN]: "인사 담당자",
  [ROLES.HEALTH_MANAGER]: "보건 담당자",
  [ROLES.EMPLOYEE]: "임직원",
};

/** 로그인 후 역할별 첫 화면(IA v0.4 6장 역할별 화면 전환) */
export const ROLE_HOME_PATHS = {
  [ROLES.OPERATOR]: "/ops",
  [ROLES.COMPANY_ADMIN]: "/corp",
  [ROLES.HEALTH_MANAGER]: "/health",
  [ROLES.EMPLOYEE]: "/me",
};

/** 역할별 메뉴 영역. menus.js의 MENUS 키와 같다. */
export const ROLE_AREAS = {
  [ROLES.OPERATOR]: "ops",
  [ROLES.COMPANY_ADMIN]: "corp",
  [ROLES.HEALTH_MANAGER]: "health",
  [ROLES.EMPLOYEE]: "me",
};

/** 관리 화면과 "내 건강"을 오갈 수 있는 역할(IA v0.4 5장) */
export const MY_HEALTH_SWITCH_ROLES = [
  ROLES.COMPANY_ADMIN,
  ROLES.HEALTH_MANAGER,
];

/** "내 건강"(/me)에 들어갈 수 있는 역할. 운영자는 건강정보 화면을 쓰지 않는다. */
export const MY_HEALTH_ROLES = [...MY_HEALTH_SWITCH_ROLES, ROLES.EMPLOYEE];

export function getHomePath(role) {
  return ROLE_HOME_PATHS[role] ?? "/login";
}
