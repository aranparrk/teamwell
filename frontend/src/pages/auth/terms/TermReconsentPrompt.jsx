import { useEffect, useState } from "react";
import { useLocation, useNavigate } from "react-router";
import { getTermConsents } from "../../../api/authApi";
import { useAuth } from "../../../auth/AuthContext";
import TermReconsentDialog from "./TermReconsentDialog";

const MY_PAGE_PATH = "/my-page";

/**
 * 로그인하면 약관 동의 현황을 한 번 확인하고, 동의가 필요하면 재동의 창을 띄운다(API-AUTH-021).
 * 동의하거나 로그아웃할 때까지 화면을 쓸 수 없다. 화면에서만 막고 서버 API는 막지 않는다(명세 범위 제외).
 */
export default function TermReconsentPrompt() {
  const { account } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  const accountId = account?.accountId ?? null;
  // 창을 띄울 계정. 로그아웃하거나 다른 계정으로 바뀌면 값이 달라져 창이 닫힌다.
  const [promptAccountId, setPromptAccountId] = useState(null);

  useEffect(() => {
    if (accountId === null) {
      return undefined;
    }
    let ignore = false;
    getTermConsents()
      .then(({ allRequiredAgreed }) => {
        if (!ignore && !allRequiredAgreed) {
          setPromptAccountId(accountId);
        }
      })
      .catch((error) => {
        // 약관 조회 장애로 서비스 전체가 막히지 않게 창을 띄우지 않고 실패만 콘솔에 남긴다(COM-07).
        console.error("약관 동의 현황 조회 실패", error);
      });
    return () => {
      ignore = true;
      setPromptAccountId(null);
    };
  }, [accountId]);

  function handleAgreed() {
    setPromptAccountId(null);
    if (location.pathname === MY_PAGE_PATH) {
      // 창 뒤에 보이는 동의 내역이 새로 불러오도록 같은 주소를 다시 연다.
      navigate(location, { replace: true, state: location.state });
    }
  }

  if (accountId === null || promptAccountId !== accountId) {
    return null;
  }
  return <TermReconsentDialog onAgreed={handleAgreed} />;
}
