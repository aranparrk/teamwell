import { useEffect, useMemo, useState } from "react";
import { clearAccessToken, setAccessToken } from "../api/accessToken";
import { logout } from "../api/authApi";
import { refreshAccessToken, setAuthHandlers } from "../api/client";
import { AuthContext } from "./AuthContext";

// 로그인 응답에서 화면이 쓰는 값만 꺼낸다. 토큰 원문은 Context에 넣지 않는다.
function toAccount(loginData) {
  return {
    accountId: loginData.accountId,
    role: loginData.role,
    companyId: loginData.companyId ?? null,
    employeeId: loginData.employeeId ?? null,
  };
}

/**
 * 로그인한 사용자·역할을 여러 화면이 함께 쓰게 하는 Provider.
 * 처음 열 때 쿠키(TW_REFRESH)로 토큰을 다시 받아 새로고침해도 로그인이 유지되게 한다.
 */
export default function AuthProvider({ children }) {
  const [status, setStatus] = useState("loading");
  const [account, setAccount] = useState(null);

  useEffect(() => {
    setAuthHandlers({
      onRefreshed: (loginData) => {
        setAccount(toAccount(loginData));
        setStatus("authenticated");
      },
      onAuthFailure: () => {
        setAccount(null);
        setStatus("anonymous");
      },
    });

    let ignore = false;
    refreshAccessToken().catch(() => {
      // 쿠키가 없거나 세션이 끝난 것은 "로그인 안 한 상태"다. 실패가 아니라 정상 흐름이라 로그인 화면으로 보낸다.
      if (!ignore) {
        setStatus("anonymous");
      }
    });

    return () => {
      ignore = true;
      setAuthHandlers({});
    };
  }, []);

  // 값이 바뀔 때만 새 객체를 만들어 Context를 쓰는 화면이 불필요하게 다시 그려지지 않게 한다(FE-10).
  const value = useMemo(
    () => ({
      status,
      account,
      signIn: (loginData) => {
        setAccessToken(loginData.accessToken);
        setAccount(toAccount(loginData));
        setStatus("authenticated");
      },
      // 서버 세션을 폐기한 뒤 화면의 로그인 상태를 지운다.
      signOut: async () => {
        try {
          await logout();
        } catch (error) {
          // 서버 호출이 실패해도 이 화면에서는 로그아웃시킨다. 사용자는 "로그아웃" 버튼을 눌렀기 때문이다.
          // 서버 세션은 남지만 8시간 뒤 만료된다. 실패는 숨기지 않고 콘솔에 남긴다(COM-07).
          console.error("로그아웃 요청 실패", error);
        } finally {
          clearAccessToken();
          setAccount(null);
          setStatus("anonymous");
        }
      },
    }),
    [status, account],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
