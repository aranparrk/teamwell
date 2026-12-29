import { useEffect, useState } from "react";
import { getErrorMessage } from "../../../api/errorMessage";
import { getMyExamResult } from "../../../api/myExamResultApi";

const LOADING = { status: "loading", result: null, errorMessage: null };

/**
 * 내 검진 결과 한 건을 불러온다(API-EMP-009).
 * @param {string} submissionId 주소의 제출 ID
 * @returns {{ status: "loading" | "success" | "error", result: object | null, errorMessage: string | null, reload: () => void }}
 */
export default function useMyExamResult(submissionId) {
  const [state, setState] = useState(LOADING);
  const [reloadCount, setReloadCount] = useState(0);

  useEffect(() => {
    let ignore = false;
    getMyExamResult(submissionId)
      .then((result) => {
        if (!ignore) {
          setState({ status: "success", result, errorMessage: null });
        }
      })
      .catch((error) => {
        if (!ignore) {
          setState({
            ...LOADING,
            status: "error",
            errorMessage: getErrorMessage(error),
          });
        }
      });
    return () => {
      ignore = true;
    };
  }, [submissionId, reloadCount]);

  const reload = () => {
    setState(LOADING);
    setReloadCount((count) => count + 1);
  };

  return { ...state, reload };
}
