import { Bell, ChevronRight, LogOut } from "lucide-react";
import styled from "styled-components";
import Avatar from "../display/Avatar";
import Button from "../form/Button";
import IconButton from "../form/IconButton";
import Icon from "../Icon";
import BrandLogo from "./BrandLogo";
import ThemeToggleButton from "./ThemeToggleButton";

const Header = styled.header`
  position: sticky;
  z-index: 5;
  top: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-sm);
  height: var(--layout-header-height);
  padding-inline: var(--space-page);
  border-block-end: 1px solid var(--color-line);
  background: var(--color-surface);

  @media (max-width: 720px) {
    padding-inline: var(--space-lg);
  }
`;

const Account = styled.div`
  display: flex;
  align-items: center;
  gap: var(--space-sm);
`;

const Profile = styled.div`
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  padding-inline: var(--space-lg) var(--space-xs);
  border-inline-start: 1px solid var(--color-line);

  @media (max-width: 720px) {
    display: none;
  }
`;

// 누를 수 있는 프로필. 좁은 화면에서는 글자를 숨기고 아바타만 남겨 마이페이지로 갈 수 있게 한다.
const ProfileButton = styled(Profile)`
  padding-block: 0;
  border-width: 0;
  border-inline-start-width: 1px;
  background: none;
  color: inherit;
  font: inherit;
  text-align: start;
  cursor: pointer;

  &:hover strong {
    text-decoration: underline;
  }

  @media (max-width: 720px) {
    display: flex;
    padding-inline: var(--space-sm) 0;

    > :not(:first-child) {
      display: none;
    }
  }
`;

const ProfileText = styled.span`
  display: grid;
  margin-inline-end: var(--space-xs);

  strong {
    font-size: var(--font-size-menu);
  }

  small {
    color: var(--color-text-muted);
    font-size: var(--font-size-caption);
  }
`;

const Notification = styled(IconButton)`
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

const Logout = styled(Button)`
  padding-inline: var(--space-sm) 0;

  @media (max-width: 720px) {
    span {
      display: none;
    }
  }
`;

export default function AppHeader({
  userName,
  roleLabel,
  avatarSrc,
  hasUnreadNotifications,
  onNotifications,
  onProfile,
  onLogout,
}) {
  const profile = (
    <>
      <Avatar name={userName} src={avatarSrc} shape="rounded" decorative />
      <ProfileText>
        <strong>{userName}</strong>
        {roleLabel && <small>{roleLabel}</small>}
      </ProfileText>
      <Icon icon={ChevronRight} size="sm" />
    </>
  );

  return (
    <Header>
      <BrandLogo />
      <Account>
        <ThemeToggleButton />
        {onNotifications && (
          <Notification
            label={hasUnreadNotifications ? "새 알림" : "알림"}
            icon={Bell}
            iconSize="menu"
            data-unread={hasUnreadNotifications}
            onClick={onNotifications}
          />
        )}
        {userName &&
          (onProfile ? (
            <ProfileButton
              as="button"
              type="button"
              aria-label={[userName, roleLabel, "마이페이지"]
                .filter(Boolean)
                .join(" ")}
              onClick={onProfile}
            >
              {profile}
            </ProfileButton>
          ) : (
            <Profile>{profile}</Profile>
          ))}

        {onLogout && (
          <Logout
            variant="ghost"
            aria-label="로그아웃"
            leftIcon={<Icon icon={LogOut} size="sm" />}
            onClick={onLogout}
          >
            <span>로그아웃</span>
          </Logout>
        )}
      </Account>
    </Header>
  );
}
