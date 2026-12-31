import { useEffect, useState } from "react";
import { getErrorMessage } from "../../../api/errorMessage";
import {
  getExamSubmissions,
  getExamSubmissionStatus,
} from "../../../api/myExamSubmissionApi";

// 한 검진 건의 재제출은 몇 번 안 되므로 서버가 허용하는 최대 건수로 한 번에 받는다.
const MAX_PAGE_SIZE = 100;

const LOADING = {
  status: "loading",
  items: [],
  latest: null,
  errorMessage: null,
};

// 최신 제출의 사유까지 보여 주려고 이력을 받은 뒤 첫 건의 상태를 이어서 조회한다.
async function fetchHistory(assignmentId) {
  const { items } = await getExamSubmissions(assignmentId, {
    size: MAX_PAGE_SIZE,
  });
  const latest = items[0]
    ? await getExamSubmissionStatus(items[0].submissionId)
    : null;
  return { items, latest };
}

/**
 * 검진 한 건의 제출 이력과 최신 제출 상태를 불러온다(API-EMP-006, 007).
 * @param {string} assignmentId 주소의 일정 ID
 * @returns {{ status: "loading" | "success" | "error", items: object[], latest: object | null, errorMessage: string | null, reload: () => void }}
 */
export default function useSubmissionHistory(assignmentId) {
  const [result, setResult] = useState(LOADING);
  const [reloadCount, setReloadCount] = useState(0);

  useEffect(() => {
    // 화면을 떠난 뒤 늦게 온 응답은 버린다.
    let ignore = false;
    fetchHistory(assignmentId)
      .then((data) => {
        if (!ignore) {
          setResult({ status: "success", ...data, errorMessage: null });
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
  }, [assignmentId, reloadCount]);

  const reload = () => {
    setResult(LOADING);
    setReloadCount((count) => count + 1);
  };

  return { ...result, reload };
}
