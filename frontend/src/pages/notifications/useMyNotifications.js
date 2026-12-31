import { useCallback, useEffect, useRef, useState } from "react";
import { getErrorMessage } from "../../api/errorMessage";
import {
  getNotifications,
  markNotificationRead,
} from "../../api/notificationApi";

const LOADING = {
  status: "loading",
  items: [],
  page: 0,
  totalPages: 0,
  errorMessage: null,
};

/**
 * 헤더 종에 필요한 안 읽은 알림 수와 알림 목록을 불러온다(API-COMMON-001). 읽음 처리(API-COMMON-002)도 맡는다.
 * @param {string} pathname 지금 화면 주소. 화면을 옮길 때마다 안 읽은 알림 수를 새로 받는다.
 * @returns {{ status: "loading" | "success" | "error", items: object[], errorMessage: string | null, page: number, hasMore: boolean, unreadCount: number, load: (page?: number) => void, read: (notification: object) => Promise<void> }}
 */
export default function useMyNotifications(pathname) {
  const [list, setList] = useState(LOADING);
  const [unreadCount, setUnreadCount] = useState(0);
  const lastRequest = useRef(0);
  const lastCountRequest = useRef(0);

  const refreshUnreadCount = useCallback(async () => {
    lastCountRequest.current += 1;
    const request = lastCountRequest.current;
    try {
      // 수만 필요하므로 한 건만 받고 전체 건수를 쓴다.
      const { totalCount } = await getNotifications({
        unreadOnly: true,
        size: 1,
      });
      // 읽음 처리 전에 보낸 요청의 응답이 늦게 와서 최신 수를 덮지 않게 한다.
      if (request === lastCountRequest.current) setUnreadCount(totalCount);
    } catch (error) {
      // 종의 표시를 못 바꿔도 화면은 쓸 수 있으므로 실패는 콘솔에 남긴다(COM-07).
      console.error("안 읽은 알림 수 조회 실패", error);
    }
  }, []);

  useEffect(() => {
    refreshUnreadCount();
  }, [pathname, refreshUnreadCount]);

  /** 목록을 불러온다. 0쪽이면 처음부터, 그 뒤 쪽이면 지금 목록 아래에 이어 붙인다. */
  const load = async (page = 0) => {
    lastRequest.current += 1;
    const request = lastRequest.current;
    setList((prev) =>
      page === 0 ? LOADING : { ...prev, status: "loading", errorMessage: null },
    );
    try {
      const { items, totalPages } = await getNotifications({ page, size: 10 });
      // 그사이 목록을 다시 열었으면 늦게 온 응답은 버린다.
      if (request !== lastRequest.current) return;
      setList((prev) => {
        // 더 보기 전에 새 알림이 오면 쪽이 밀려 같은 알림이 또 올 수 있어 걸러 낸다.
        const shownIds = new Set(prev.items.map((item) => item.notificationId));
        return {
          status: "success",
          items: [
            ...prev.items,
            ...items.filter((item) => !shownIds.has(item.notificationId)),
          ],
          page,
          totalPages,
          errorMessage: null,
        };
      });
    } catch (error) {
      if (request !== lastRequest.current) return;
      setList((prev) => ({
        ...prev,
        status: "error",
        errorMessage: getErrorMessage(error),
      }));
    }
  };

  const read = async ({ notificationId, readAt }) => {
    if (readAt) return;
    try {
      await markNotificationRead(notificationId);
      await refreshUnreadCount();
    } catch (error) {
      // 읽음 표시에 실패해도 해당 화면으로는 가야 하므로 막지 않는다. 안 읽음으로 남아 다시 누를 수 있다(COM-07).
      console.error("알림 읽음 처리 실패", error);
    }
  };

  return {
    ...list,
    hasMore: list.page + 1 < list.totalPages,
    unreadCount,
    load,
    read,
  };
}
