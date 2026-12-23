import { useEffect, useState } from "react";
import { getExamAssignments } from "../../api/examAssignmentApi";
import { getErrorMessage } from "../../api/errorMessage";

// 다음 검진은 전체 일정에서 골라야 하므로 서버가 허용하는 최대 건수로 한 번에 받는다.
const MAX_PAGE_SIZE = 100;

/**
 * 내 검진 일정 목록을 불러온다. 상태는 loading → success 또는 error.
 * @returns {{
 *   status: "loading" | "success" | "error",
 *   items: object[],
 *   errorMessage: string | null,
 *   reload: () => void,
 * }}
 */
export default function useExamAssignments() {
  const [state, setState] = useState({
    status: "loading",
    items: [],
    errorMessage: null,
  });
  const [reloadCount, setReloadCount] = useState(0);

  useEffect(() => {
    let ignore = false;
    getExamAssignments({ size: MAX_PAGE_SIZE })
      .then((data) => {
        if (!ignore) {
          setState({
            status: "success",
            items: data.items,
            errorMessage: null,
          });
        }
      })
      .catch((error) => {
        // 실패를 빈 목록으로 숨기지 않고 오류 상태로 알린다(COM-07).
        if (!ignore) {
          setState({
            status: "error",
            items: [],
            errorMessage: getErrorMessage(error),
          });
        }
      });
    return () => {
      ignore = true;
    };
  }, [reloadCount]);

  const reload = () => {
    setState({ status: "loading", items: [], errorMessage: null });
    setReloadCount((count) => count + 1);
  };

  return { ...state, reload };
}
