import { useNavigate } from "react-router";
import { useAuth } from "../../../auth/AuthContext";
import { getHomePath } from "../../../auth/roles";

/**
 * 새 소속 연결이 끝난 뒤의 이동. 최초 인사 담당자는 바로 로그인되고, 임직원은 로그인 화면으로 간다.
 * @returns {(result: { login: object | null }) => void} reaffiliate()의 응답을 넘긴다
 */
export default function useReaffiliationFinish() {
  const { signIn } = useAuth();
  const navigate = useNavigate();

  return function finishReaffiliation({ login }) {
    if (login) {
      signIn(login);
      navigate(getHomePath(login.role), { replace: true });
      return;
    }
    navigate("/login", {
      replace: true,
      state: { reaffiliationCompleted: true },
    });
  };
}
