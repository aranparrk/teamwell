import { useCallback, useEffect, useRef, useState } from "react";
import { getErrorMessage } from "../../api/errorMessage";
import {
  getNotifications,
  markNotificationRead,
} from "../../api/notificationApi";
import { connectNotifications } from "../../api/notificationSocket";

const LOADING = {
  status: "loading",
  items: [],
  page: 0,
  totalPages: 0,
  errorMessage: null,
};

/**
 * 헤더 종에 필요한 안 읽은 알림 수와 알림 목록을 불러온다(API-COMMON-001). 읽음 처리(API-COMMON-002)도 맡는다.
 * 새 알림이 오면 실시간 연결(API-COMMON-003)로 바로 안다. 연결은 신호로만 쓰고 내용은 목록 API로 다시 받는다.
 * @param {string} pathname 지금 화면 주소. 화면을 옮길 때마다 안 읽은 알림 수를 새로 받는다.
 * @param {boolean} open 알림 목록이 펼쳐져 있는지. 펼쳐져 있으면 새 알림을 목록 맨 위에 붙이고, 접혀 있으면 arrived로 준다.
 * @returns {{ status: "loading" | "success" | "error", items: object[], errorMessage: string | null, page: number, hasMore: boolean, unreadCount: number, arrived: object | null, dismissArrived: () => void, load: (page?: number) => void, read: (notification: object) => Promise<void> }}
 */
export default function useMyNotifications(pathname, open) {
  const [list, setList] = useState(LOADING);
  const [unreadCount, setUnreadCount] = useState(0);
  const [arrived, setArrived] = useState(null);
  const lastRequest = useRef(0);
  const lastCountRequest = useRef(0);
  const openRef = useRef(open);

  useEffect(() => {
    openRef.current = open;
  }, [open]);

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

  useEffect(() => {
    /** 최신 알림을 받아 펼친 목록에는 맨 위에 붙이고, 접혀 있으면 방금 온 알림 한 건을 팝업으로 알린다. */
    const receiveNewItems = async (arrivedId) => {
      try {
        const { items } = await getNotifications({ page: 0, size: 10 });
        if (!openRef.current) {
          const item = items.find(
            ({ notificationId }) => notificationId === arrivedId,
          );
          if (item) setArrived(item);
          return;
        }
        setList((prev) => {
          const shownIds = new Set(
            prev.items.map((item) => item.notificationId),
          );
          return {
            ...prev,
            items: [
              ...items.filter((item) => !shownIds.has(item.notificationId)),
              ...prev.items,
            ],
          };
        });
      } catch (error) {
        // 종의 표시는 따로 갱신되고 알림은 목록을 열면 볼 수 있으므로, 보던 화면을 막지 않고 콘솔에 남긴다(COM-07).
        console.error("새 알림 조회 실패", error);
      }
    };

    return connectNotifications({
      onConnected: () => {
        refreshUnreadCount();
        if (openRef.current) receiveNewItems();
      },
      onNotification: ({ notificationId }) => {
        refreshUnreadCount();
        receiveNewItems(notificationId);
      },
      // 토큰이 만료됐으면 이 요청이 401을 받아 공통 클라이언트가 토큰을 갱신한다. 갱신도 안 되면 로그인 화면으로 간다.
      beforeReconnect: refreshUnreadCount,
    });
  }, [refreshUnreadCount]);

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

  const dismissArrived = useCallback(() => setArrived(null), []);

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
    arrived,
    dismissArrived,
    load,
    read,
  };
}
