import { useEffect, useState } from "react";
import { getErrorMessage } from "../../../api/errorMessage";
import { getExamAssignment } from "../../../api/examAssignmentApi";

const LOADING = { status: "loading", assignment: null, errorMessage: null };

/**
 * 내 검진 일정 한 건을 불러온다(API-EMP-003).
 * @param {string} assignmentId 주소의 일정 ID
 * @returns {{ status: "loading" | "success" | "error", assignment: object | null, errorMessage: string | null, reload: () => void }}
 */
export default function useExamAssignment(assignmentId) {
  const [result, setResult] = useState(LOADING);
  const [reloadCount, setReloadCount] = useState(0);

  useEffect(() => {
    // 화면을 떠난 뒤 늦게 온 응답은 버린다.
    let ignore = false;
    getExamAssignment(assignmentId)
      .then((assignment) => {
        if (!ignore) {
          setResult({ status: "success", assignment, errorMessage: null });
        }
      })
      .catch((error) => {
        if (!ignore) {
          setResult({
            status: "error",
            assignment: null,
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
