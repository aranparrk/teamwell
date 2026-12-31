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
 * 승인된 내 검진 결과를 페이지 단위로 불러온다(API-EMP-008, 010).
 * @param {number} [size] 한 페이지 건수
 * @param {(params: { page: number, size: number }) => Promise<object>} [fetchResults] 목록 API 함수.
 *   화면을 그릴 때마다 새로 만든 함수를 넘기면 계속 다시 조회하므로, API 함수를 그대로 넘긴다.
 * @returns {{ status: "loading" | "success" | "error", items: object[], totalPages: number, errorMessage: string | null, page: number, changePage: (page: number) => void, reload: () => void }}
 *   page는 0부터 센다.
 */
export default function useMyExamResults(
  size = 10,
  fetchResults = getMyExamResults,
) {
  const [result, setResult] = useState(LOADING);
  const [page, setPage] = useState(0);
  const [reloadCount, setReloadCount] = useState(0);

  useEffect(() => {
    // 화면을 떠났거나 다른 쪽으로 넘어간 뒤 늦게 온 응답은 버린다.
    let ignore = false;
    fetchResults({ page, size })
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
  }, [page, size, fetchResults, reloadCount]);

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
