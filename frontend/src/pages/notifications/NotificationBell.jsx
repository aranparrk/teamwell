import { useEffect, useId, useRef, useState } from "react";
import { Bell } from "lucide-react";
import { useLocation, useNavigate } from "react-router";
import styled from "styled-components";
import EmptyState from "../../components/feedback/EmptyState";
import ErrorState from "../../components/feedback/ErrorState";
import Spinner from "../../components/feedback/Spinner";
import StatusBadge from "../../components/display/StatusBadge";
import Button from "../../components/form/Button";
import IconButton from "../../components/form/IconButton";
import { formatDateTime } from "../me/submission/reviewStatus";
import { getNotificationPath } from "./getNotificationPath";
import NotificationPopup from "./NotificationPopup";
import useMyNotifications from "./useMyNotifications";

const Area = styled.div`
  position: relative;
`;

const BellButton = styled(IconButton)`
  position: relative;
`;

// 종 그림의 오른쪽 위 모서리에 걸친다. 바탕색 테두리로 종과 숫자를 떼어 놓는다.
const Count = styled.span`
  position: absolute;
  inset-block-start: 1px;
  inset-inline-start: 58%;
  min-width: 16px;
  padding-inline: 4px;
  border-radius: var(--radius-full);
  background: var(--color-brand);
  box-shadow: 0 0 0 2px var(--color-surface);
  color: var(--color-on-brand);
  font-size: 10px;
  font-weight: var(--font-weight-semibold);
  line-height: 16px;
  text-align: center;
  pointer-events: none;
`;

const Panel = styled.section`
  position: absolute;
  inset-block-start: calc(100% + var(--space-sm));
  inset-inline-end: 0;
  width: var(--layout-dialog-max-width);
  max-height: 70dvh;
  overflow-y: auto;
  border: 1px solid var(--color-line);
  border-radius: var(--radius-lg);
  background: var(--color-surface);
  box-shadow: var(--shadow-modal);

  @media (max-width: 720px) {
    position: fixed;
    inset-block-start: var(--layout-header-height);
    inset-inline: var(--space-lg);
    width: auto;
  }
`;

const Title = styled.h2`
  padding: var(--space-lg) var(--space-card);
  border-block-end: 1px solid var(--color-line);
  font-size: var(--font-size-emphasis);
  line-height: var(--line-height-emphasis);
`;

const List = styled.ul`
  margin: 0;
  padding: 0;
  list-style: none;

  li:last-child > button {
    border-block-end: 0;
  }
`;

const Item = styled.button`
  display: grid;
  gap: var(--space-xs);
  width: 100%;
  padding: var(--space-md) var(--space-card);
  border: 0;
  border-block-end: 1px solid var(--color-line);
  background: ${({ $unread }) =>
    $unread ? "var(--color-lavender)" : "var(--color-surface)"};
  color: var(--color-text);
  font: inherit;
  text-align: start;
  cursor: pointer;

  &:hover strong {
    text-decoration: underline;
  }

  small {
    color: var(--color-text-muted);
    font-size: var(--font-size-caption);
  }
`;

const ItemTitle = styled.span`
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-sm);

  strong {
    font-size: var(--font-size-menu);
  }
`;

const Body = styled.span`
  overflow-wrap: anywhere;
  white-space: pre-line;

  ${({ $clamped }) =>
    $clamped &&
    `
    display: -webkit-box;
    overflow: hidden;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 2;
  `}
`;

const Footer = styled.div`
  display: grid;
  justify-items: center;
  padding: var(--space-md);
`;

// 부서는 명부에 없을 수 있고, 시스템이 예약해 보낸 알림에는 보낸 담당자가 없다.
function getSenderLabel({ senderName, senderDepartment }) {
  if (!senderName) return "자동 알림";
  return senderDepartment ? `${senderDepartment} ${senderName}` : senderName;
}

/** 헤더의 종 아이콘과 내 알림 목록. 안 읽은 알림이 있으면 종에 개수가 붙는다. */
export default function NotificationBell() {
  const { pathname } = useLocation();
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const areaRef = useRef(null);
  const bellRef = useRef(null);
  const panelId = useId();
  const {
    status,
    items,
    errorMessage,
    hasMore,
    page,
    unreadCount,
    arrived,
    dismissArrived,
    load,
    read,
  } = useMyNotifications(pathname, open);

  useEffect(() => {
    if (!open) return undefined;
    function closeOutside(event) {
      if (!areaRef.current.contains(event.target)) setOpen(false);
    }
    document.addEventListener("pointerdown", closeOutside);
    return () => document.removeEventListener("pointerdown", closeOutside);
  }, [open]);

  const toggle = () => {
    dismissArrived();
    if (!open) load();
    setOpen(!open);
  };

  const openNotification = (notification) => {
    setOpen(false);
    dismissArrived();
    read(notification);
    navigate(getNotificationPath(notification));
  };

  return (
    <Area
      ref={areaRef}
      onKeyDown={(event) => {
        if (event.key === "Escape" && open) {
          setOpen(false);
          bellRef.current.focus();
        }
      }}
    >
      <BellButton
        ref={bellRef}
        label={unreadCount > 0 ? `알림, 안 읽음 ${unreadCount}개` : "알림"}
        icon={Bell}
        iconSize="menu"
        aria-expanded={open}
        aria-controls={open ? panelId : undefined}
        onClick={toggle}
      />
      {/* 개수는 버튼 이름에 이미 있어 화면 낭독기에는 숨긴다. */}
      {unreadCount > 0 && (
        <Count aria-hidden="true">
          {unreadCount > 99 ? "99+" : unreadCount}
        </Count>
      )}
      {/* 화면 낭독기가 새로 뜬 내용을 읽도록 status 자리를 항상 두고 안쪽만 바꾼다. */}
      <div role="status">
        {arrived && (
          <NotificationPopup
            key={arrived.notificationId}
            title={arrived.title}
            onOpen={() => openNotification(arrived)}
            onDismiss={dismissArrived}
          />
        )}
      </div>
      {open && (
        <Panel id={panelId} aria-label="내 알림">
          <Title>알림</Title>
          {items.length > 0 && (
            <List>
              {items.map((item) => (
                <li key={item.notificationId}>
                  <Item
                    type="button"
                    $unread={!item.readAt}
                    onClick={() => openNotification(item)}
                  >
                    <ItemTitle>
                      <strong>{item.title}</strong>
                      {!item.readAt && (
                        <StatusBadge tone="info" showIcon={false}>
                          안 읽음
                        </StatusBadge>
                      )}
                    </ItemTitle>
                    {/* 사후관리 안내는 길고 눌러서 전체를 볼 수 있어 두 줄만 보여 준다. */}
                    <Body $clamped={item.type === "FOLLOW_UP_GUIDANCE"}>
                      {item.body}
                    </Body>
                    <small>
                      {getSenderLabel(item)} · {formatDateTime(item.sentAt)}
                    </small>
                  </Item>
                </li>
              ))}
            </List>
          )}
          {status === "loading" && (
            <Footer>
              <Spinner label="알림을 불러오고 있어요." />
            </Footer>
          )}
          {status === "error" && (
            <ErrorState
              title="알림을 불러오지 못했어요."
              description={errorMessage}
              onRetry={() => load(items.length === 0 ? 0 : page + 1)}
            />
          )}
          {status === "success" && items.length === 0 && (
            <EmptyState icon={Bell} title="받은 알림이 없어요." />
          )}
          {status === "success" && hasMore && (
            <Footer>
              <Button variant="ghost" size="sm" onClick={() => load(page + 1)}>
                더 보기
              </Button>
            </Footer>
          )}
        </Panel>
      )}
    </Area>
  );
}
