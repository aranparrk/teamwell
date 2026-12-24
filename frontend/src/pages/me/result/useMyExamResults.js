import { useEffect, useState } from "react";
import { getErrorMessage } from "../../../api/errorMessage";
import { getMyExamResults } from "../../../api/myExamResultApi";

const LOADING = {
  status: "loading",
  items: [],
  totalPages: 0,
  errorMessage: null,
};

/**
 * 승인된 내 검진 결과를 페이지 단위로 불러온다(API-EMP-008).
 * @param {number} [size] 한 페이지 건수
 * @returns {{ status: "loading" | "success" | "error", items: object[], totalPages: number, errorMessage: string | null, page: number, changePage: (page: number) => void, reload: () => void }}
 *   page는 0부터 센다.
 */
export default function useMyExamResults(size = 10) {
  const [result, setResult] = useState(LOADING);
  const [page, setPage] = useState(0);
  const [reloadCount, setReloadCount] = useState(0);

  useEffect(() => {
    // 화면을 떠났거나 다른 쪽으로 넘어간 뒤 늦게 온 응답은 버린다.
    let ignore = false;
    getMyExamResults({ page, size })
      .then(({ items, totalPages }) => {
        if (!ignore) {
          setResult({
            status: "success",
            items,
            totalPages,
            errorMessage: null,
          });
        }
      })
      .catch((error) => {
        if (!ignore) {
          setResult({
            ...LOADING,
            status: "error",
            errorMessage: getErrorMessage(error),
          });
        }
      });
    return () => {
      ignore = true;
    };
  }, [page, size, reloadCount]);

  const changePage = (nextPage) => {
    setResult(LOADING);
    setPage(nextPage);
  };
  const reload = () => {
    setResult(LOADING);
    setReloadCount((count) => count + 1);
  };

  return { ...result, page, changePage, reload };
}
