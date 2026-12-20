import { Navigate, Outlet, useLocation } from "react-router";
import Spinner from "../components/feedback/Spinner";
import { useAuth } from "../auth/AuthContext";
import { getHomePath } from "../auth/roles";

/**
 * 로그인해야 들어갈 수 있는 화면을 감싼다.
 * allowedRoles를 주면 그 역할만 통과하고, 다른 역할은 자기 첫 화면으로 보낸다.
 * 화면을 숨기는 것은 편의일 뿐이고 실제 권한 검사는 서버가 한다.
 *
 * @param {{ allowedRoles?: string[] }} props
 */
export default function RequireAuth({ allowedRoles }) {
  const { status, account } = useAuth();
  const location = useLocation();

  if (status === "loading") {
    return <Spinner label="로그인 정보를 확인하고 있어요." />;
  }

  if (status === "anonymous") {
    // 로그인 후 원래 가려던 화면으로 돌아갈 수 있게 주소를 넘긴다.
    return <Navigate to="/login" replace state={{ from: location }} />;
  }

  if (allowedRoles && !allowedRoles.includes(account.role)) {
    return <Navigate to={getHomePath(account.role)} replace />;
  }

  return <Outlet />;
}
