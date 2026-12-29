import { useNavigate } from "react-router";
import { MENUS, flattenMenus } from "./menus";

const MENU_ITEMS = Object.values(MENUS).flatMap(flattenMenus);

/**
 * 상세 화면 위 경로(브레드크럼)를 만든다. "목록 / 화면 제목" 순서이고, 목록을 누르면 그 화면으로 간다.
 * 메뉴에서 바로 여는 화면은 제목과 내용이 겹치므로 경로를 보여 주지 않는다.
 *
 * @param {string} title 화면 제목(PageHeader title과 같은 값)
 * @param {{ label: string }[]} [middleItems] 상세 화면의 앞 단계. label이 메뉴 이름(menus.js)과 같으면 링크가 된다. 예: [{ label: "임직원 관리" }]
 * @returns {{ label: string, href?: string, onClick?: (event: Event) => void }[] | undefined} PageHeader breadcrumbs에 그대로 넘기는 값
 */
export function usePageBreadcrumbs(title, middleItems = []) {
  const navigate = useNavigate();

  if (middleItems.length === 0) {
    return undefined;
  }

  const links = middleItems.map(({ label }) => {
    const path = MENU_ITEMS.find((item) => item.label === label)?.path;
    if (!path) {
      return { label };
    }
    return {
      label,
      href: path,
      // 새로고침 없이 이동하도록 기본 동작을 막고 navigate로 옮긴다(FE-11).
      onClick: (event) => {
        event.preventDefault();
        navigate(path);
      },
    };
  });

  return [...links, { label: title }];
}
