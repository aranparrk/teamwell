import { ArrowLeftRight } from "lucide-react";
import { useEffect, useState } from "react";
import { Outlet, useLocation, useNavigate } from "react-router";
import { getMe } from "../api/authApi";
import { useAuth } from "../auth/AuthContext";
import {
  MY_HEALTH_ROLES,
  MY_HEALTH_SWITCH_ROLES,
  ROLE_LABELS,
  getHomePath,
} from "../auth/roles";
import AppLayout from "../layouts/AppLayout";
import NotificationBell from "../pages/notifications/NotificationBell";
import { MENUS, flattenMenus } from "./menus";

// 지금 주소와 가장 길게 겹치는 메뉴를 "현재 메뉴"로 본다. /corp/employees/3이면 /corp/employees가 켜진다.
function findActivePath(pathname, items) {
  return items
    .map(({ path }) => path)
    .filter((path) => pathname === path || pathname.startsWith(`${path}/`))
    .sort((a, b) => b.length - a.length)[0];
}

/**
 * 로그인 이후 화면의 틀(FE-12). 헤더·사이드바는 여기서 한 번만 그리고 각 화면은 <Outlet />에 그린다.
 * 인사·보건 담당자에게는 "내 건강" ↔ 관리 화면 전환 메뉴를 붙인다(재로그인 없음, 같은 토큰).
 *
 * @param {{ area: "ops" | "corp" | "health" | "me" }} props
 */
export default function AppShell({ area }) {
  const { account, signOut } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  const [me, setMe] = useState(null);

  // 헤더에 보여 줄 이름을 내 정보 API로 한 번 받아 온다. 운영자는 명부가 없어 이름 대신 이메일을 쓴다.
  useEffect(() => {
    let ignore = false;
    getMe()
      .then((data) => {
        if (!ignore) {
          setMe(data);
        }
      })
      .catch((error) => {
        // 이름을 못 받아도 화면은 쓸 수 있으므로 기본 표시를 유지하고 실패는 콘솔에 남긴다(COM-07).
        // 세션이 끝난 401은 공통 클라이언트가 갱신·로그아웃 처리를 한다.
        console.error("내 정보 조회 실패", error);
      });
    return () => {
      ignore = true;
    };
  }, [account.accountId]);

  const canSwitch = MY_HEALTH_SWITCH_ROLES.includes(account.role);
  const switchItem =
    area === "me"
      ? { label: "관리 화면으로 전환", path: getHomePath(account.role) }
      : { label: "내 건강으로 전환", path: "/me" };
  const items = canSwitch
    ? [...MENUS[area], { ...switchItem, icon: ArrowLeftRight }]
    : MENUS[area];

  // Sidebar는 공통 컴포넌트라 <a href>를 그린다. 새로고침 없이 이동하도록 기본 동작을 막고 navigate로 옮긴다(FE-11).
  const toLink = ({ label, path }) => ({
    label,
    href: path,
    onClick: (event) => {
      event.preventDefault();
      navigate(path);
    },
  });
  const menuItems = items.map(({ icon, children, ...item }) =>
    children
      ? { label: item.label, icon, children: children.map(toLink) }
      : { ...toLink(item), icon },
  );

  return (
    <AppLayout
      userName={me?.name ?? me?.email ?? `계정 ${account.accountId}`}
      roleLabel={ROLE_LABELS[account.role]}
      // 알림은 직원에게만 간다. 운영자는 직원이 아니라 받을 알림이 없어 종을 보여 주지 않는다.
      notificationBell={
        MY_HEALTH_ROLES.includes(account.role) && <NotificationBell />
      }
      onProfile={() => navigate("/my-page")}
      onLogout={async () => {
        // 서버가 쿠키를 지운 다음 이동해야, 로그인 화면이 남은 쿠키로 다시 로그인되지 않는다.
        await signOut();
        navigate("/login", { replace: true });
      }}
      menuItems={menuItems}
      activePath={findActivePath(location.pathname, flattenMenus(MENUS[area]))}
    >
      <Outlet />
    </AppLayout>
  );
}
