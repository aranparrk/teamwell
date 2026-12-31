import { useEffect, useState } from "react";
import { Bell, X } from "lucide-react";
import styled, { keyframes } from "styled-components";
import IconButton from "../../components/form/IconButton";
import Icon from "../../components/Icon";

// 저절로 사라지기 시작할 때까지의 시간. 사라져도 종의 숫자와 목록에는 남는다.
const SHOW_MILLIS = 6000;
const FADE_MILLIS = 400;

const fadeIn = keyframes`
  from {
    opacity: 0;
    transform: translateY(calc(var(--space-sm) * -1));
  }
`;

const Box = styled.div`
  position: absolute;
  inset-block-start: calc(100% + var(--space-lg));
  inset-inline-end: 0;
  display: flex;
  align-items: center;
  gap: var(--space-xs);
  width: 300px;
  padding: var(--space-sm);
  border: 1px solid var(--color-line);
  border-radius: var(--radius-lg);
  background: var(--color-surface);
  box-shadow: var(--shadow-card);
  opacity: ${({ $leaving }) => ($leaving ? 0 : 1)};
  transition: opacity ${FADE_MILLIS}ms ease-in;
  animation: ${fadeIn} ${FADE_MILLIS}ms ease-out;

  @media (prefers-reduced-motion: reduce) {
    transition: none;
    animation: none;
  }

  @media (max-width: 720px) {
    position: fixed;
    inset-block-start: calc(var(--layout-header-height) + var(--space-sm));
    inset-inline: var(--space-lg);
    width: auto;
  }
`;

const OpenButton = styled.button`
  display: flex;
  flex: 1;
  align-items: center;
  gap: var(--space-md);
  min-width: 0;
  padding: 0;
  border: 0;
  background: none;
  color: var(--color-text);
  font: inherit;
  text-align: start;
  cursor: pointer;

  &:hover strong {
    text-decoration: underline;
  }
`;

const IconCircle = styled.span`
  display: grid;
  flex-shrink: 0;
  place-items: center;
  width: 36px;
  aspect-ratio: 1;
  border-radius: var(--radius-full);
  background: var(--color-lavender);
  color: var(--color-brand);
`;

const Text = styled.span`
  display: grid;
  min-width: 0;

  small {
    color: var(--color-text-muted);
    font-size: var(--font-size-caption);
  }

  strong {
    overflow-wrap: anywhere;
    font-size: var(--font-size-menu);
    font-weight: var(--font-weight-semibold);
  }
`;

/**
 * 새 알림이 왔을 때 종 아래에 잠깐 뜨는 팝업. 서서히 나타나고 서서히 사라진다.
 * 옆 사람이 볼 수 있어 제목만 보여 준다. 본문에는 건강정보가 있을 수 있다.
 * @param {{ title: string, onOpen: () => void, onDismiss: () => void }} props onDismiss는 다 사라진 뒤에 부른다.
 */
export default function NotificationPopup({ title, onOpen, onDismiss }) {
  const [leaving, setLeaving] = useState(false);

  useEffect(() => {
    const timer = leaving
      ? setTimeout(onDismiss, FADE_MILLIS)
      : setTimeout(() => setLeaving(true), SHOW_MILLIS);
    return () => clearTimeout(timer);
  }, [leaving, onDismiss]);

  return (
    <Box $leaving={leaving}>
      <OpenButton type="button" onClick={onOpen}>
        <IconCircle>
          <Icon icon={Bell} size="sm" />
        </IconCircle>
        <Text>
          <small>새 알림</small>
          <strong>{title}</strong>
        </Text>
      </OpenButton>
      <IconButton
        icon={X}
        iconSize="sm"
        size="sm"
        label="새 알림 닫기"
        onClick={() => setLeaving(true)}
      />
    </Box>
  );
}
