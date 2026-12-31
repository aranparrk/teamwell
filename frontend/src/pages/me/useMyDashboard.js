import { useEffect, useState } from "react";
import { getErrorMessage } from "../../api/errorMessage";
import { getMyDashboard } from "../../api/myDashboardApi";

const LOADING = { status: "loading", dashboard: null, errorMessage: null };

/**
 * 내 건강 대시보드를 불러온다(API-EMP-001). 상태는 loading → success 또는 error.
 * @returns {{ status: "loading" | "success" | "error", dashboard: object | null, errorMessage: string | null, reload: () => void }}
 */
export default function useMyDashboard() {
  const [state, setState] = useState(LOADING);
  const [reloadCount, setReloadCount] = useState(0);

  useEffect(() => {
    // 화면을 떠난 뒤 늦게 온 응답은 버린다.
    let ignore = false;
    getMyDashboard()
      .then((dashboard) => {
        if (!ignore) {
          setState({ status: "success", dashboard, errorMessage: null });
        }
      })
      .catch((error) => {
        if (!ignore) {
          setState({
            status: "error",
            dashboard: null,
            errorMessage: getErrorMessage(error),
          });
        }
      });
    return () => {
      ignore = true;
    };
  }, [reloadCount]);

  const reload = () => {
    setState(LOADING);
    setReloadCount((count) => count + 1);
  };

  return { ...state, reload };
}
