import { useEffect, useState } from "react";
import { startGoogleAuthorization } from "../../../api/authApi";
import redirectToGoogle from "./redirectToGoogle";

/**
 * Google 인증을 시작하고 Google 화면으로 보낸다. 로그인·가입·연결 버튼이 함께 쓴다.
 * startGoogle은 서버가 거절하면 그 오류를 그대로 던지므로, 문구는 부르는 화면이 보여 준다.
 * @returns {{ starting: boolean, startGoogle: (body: object) => Promise<void> }}
 */
export default function useGoogleStart() {
  const [starting, setStarting] = useState(false);

  // Google 화면에서 뒤로 가기를 누르면 브라우저가 떠날 때 모습 그대로 되살린다. 그때 버튼을 다시 누를 수 있게 한다.
  useEffect(() => {
    function handlePageShow(event) {
      if (event.persisted) {
        setStarting(false);
      }
    }
    window.addEventListener("pageshow", handlePageShow);
    return () => window.removeEventListener("pageshow", handlePageShow);
  }, []);

  async function startGoogle(body) {
    setStarting(true);
    try {
      const { authorizationUrl } = await startGoogleAuthorization(body);
      // 화면이 넘어갈 때까지 버튼을 막아 두려고, 성공하면 starting을 되돌리지 않는다.
      redirectToGoogle(authorizationUrl);
    } catch (error) {
      setStarting(false);
      throw error;
    }
  }

  return { starting, startGoogle };
}
