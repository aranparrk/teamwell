import { useEffect, useState } from "react";
import { getErrorCode, getErrorMessage } from "../../../api/errorMessage";
import {
  getMyFollowUpGuidance,
  updateChecklistItem,
} from "../../../api/myFollowUpGuidanceApi";
import { markNotificationRead } from "../../../api/notificationApi";

const LOADING = { status: "loading", guidance: null, errorMessage: null };

/**
 * 안내 한 건을 불러오고(API-EMP-012) 읽음으로 표시한다(API-COMMON-002). 실천 항목 체크(API-EMP-013)도 맡는다.
 * @param {string} notificationId 주소의 안내 ID
 * @returns {{ status: "loading" | "success" | "error", guidance: object | null, errorMessage: string | null, checkError: string | null, checkItem: (itemId: number, completed: boolean) => Promise<void>, reload: () => void }}
 */
export default function useMyGuidance(notificationId) {
  const [result, setResult] = useState(LOADING);
  const [checkError, setCheckError] = useState(null);
  const [reloadCount, setReloadCount] = useState(0);

  useEffect(() => {
    let ignore = false;
    getMyFollowUpGuidance(notificationId)
      .then((guidance) => {
        if (ignore) return;
        setResult({ status: "success", guidance, errorMessage: null });
        // 읽음 표시에 실패해도 안내는 읽을 수 있어야 하므로 화면은 그대로 두고 실패는 콘솔에 남긴다(COM-07).
        // TODO(#54): 읽음 처리 API가 아직 서버에 없다. 생기면 이 호출이 그대로 동작한다.
        markNotificationRead(notificationId).catch((error) => {
          console.error("안내 읽음 처리 실패", error);
        });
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
  }, [notificationId, reloadCount]);

  const reload = () => {
    setResult(LOADING);
    setReloadCount((count) => count + 1);
  };

  const checkItem = async (itemId, completed) => {
    setCheckError(null);
    try {
      const { completedAt } = await updateChecklistItem(itemId, completed);
      setResult((prev) => ({
        ...prev,
        guidance: prev.guidance && {
          ...prev.guidance,
          checklistItems: prev.guidance.checklistItems.map((item) =>
            item.itemId === itemId ? { ...item, completedAt } : item,
          ),
        },
      }));
    } catch (error) {
      setCheckError(getErrorMessage(error));
      // 화면을 연 사이에 보건 담당자가 사후관리를 끝낸 경우라, 최신 상태를 다시 받아 체크를 막는다.
      if (getErrorCode(error) === "INVALID_STATE") reload();
    }
  };

  return { ...result, checkError, checkItem, reload };
}
