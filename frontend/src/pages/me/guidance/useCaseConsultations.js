import { useEffect, useState } from "react";
import { getErrorMessage } from "../../../api/errorMessage";
import { getMyConsultations } from "../../../api/myConsultationApi";

const LOADING = { status: "loading", items: [], errorMessage: null };

// API-EMP-014에는 사후관리 건 조건이 없어, 한 번에 받을 수 있는 가장 많은 건수를 받아 화면에서 고른다.
const MAX_PAGE_SIZE = 100;

/**
 * 사후관리 한 건의 내 상담 일정을 불러온다(API-EMP-014).
 * @param {number} caseId
 * @returns {{ status: "loading" | "success" | "error", items: object[], errorMessage: string | null, reload: () => void }}
 */
export default function useCaseConsultations(caseId) {
  const [result, setResult] = useState(LOADING);
  const [reloadCount, setReloadCount] = useState(0);

  useEffect(() => {
    // 화면을 떠난 뒤 늦게 온 응답은 버린다.
    let ignore = false;
    getMyConsultations({ size: MAX_PAGE_SIZE })
      .then(({ items }) => {
        if (!ignore) {
          setResult({
            status: "success",
            items: items.filter((item) => item.caseId === caseId),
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
  }, [caseId, reloadCount]);

  const reload = () => {
    setResult(LOADING);
    setReloadCount((count) => count + 1);
  };

  return { ...result, reload };
}
