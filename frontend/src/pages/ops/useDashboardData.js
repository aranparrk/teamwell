import { useEffect, useState } from "react";

/**
 * 대시보드 카드 하나의 데이터를 불러온다. 카드마다 따로 불러와 하나가 실패해도 나머지는 보인다.
 * refreshCount가 바뀌면 보던 내용을 둔 채 다시 받는다.
 * @param {() => Promise<object>} load 렌더링마다 새로 만들지 않은 함수
 * @returns {{ status: "loading" | "ready" | "error", data?: object, error?: Error, retry: () => void }}
 */
export default function useDashboardData(load, refreshCount) {
  const [state, setState] = useState({ status: "loading" });
  const [retryCount, setRetryCount] = useState(0);

  useEffect(() => {
    let ignore = false;
    load()
      .then((data) => {
        if (!ignore) setState({ status: "ready", data });
      })
      .catch((error) => {
        if (!ignore) setState({ status: "error", error });
      });
    return () => {
      ignore = true;
    };
  }, [load, refreshCount, retryCount]);

  function retry() {
    setState({ status: "loading" });
    setRetryCount((count) => count + 1);
  }

  return { ...state, retry };
}
