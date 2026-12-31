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
import useMyNotifications from "./useMyNotifications";

const Area = styled.div`
  position: relative;
`;

const BellButton = styled(IconButton)`
  position: relative;

  &[data-unread="true"]::after {
    content: "";
    position: absolute;
    inset-block-start: var(--space-xs);
    inset-inline-end: var(--space-xs);
    width: var(--space-sm);
    aspect-ratio: 1;
    border: 2px solid var(--color-surface);
    border-radius: var(--radius-full);
    background: var(--color-error);
  }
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

/** 헤더의 종 아이콘과 내 알림 목록. 안 읽은 알림이 있으면 종에 점이 붙는다. */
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
    load,
    read,
  } = useMyNotifications(pathname);

  useEffect(() => {
    if (!open) return undefined;
    function closeOutside(event) {
      if (!areaRef.current.contains(event.target)) setOpen(false);
    }
    document.addEventListener("pointerdown", closeOutside);
    return () => document.removeEventListener("pointerdown", closeOutside);
  }, [open]);

  const toggle = () => {
    if (!open) load();
    setOpen(!open);
  };

  const openNotification = (notification) => {
    setOpen(false);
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
        data-unread={unreadCount > 0}
        onClick={toggle}
      />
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
                    <small>{formatDateTime(item.sentAt)}</small>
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
