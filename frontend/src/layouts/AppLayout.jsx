import { useId, useState } from "react";
import styled from "styled-components";
import AppHeader from "../components/layout/AppHeader";
import Sidebar from "../components/layout/Sidebar";

const Layout = styled.div`
  display: grid;
  grid-template-rows: auto 1fr;
  min-height: 100dvh;
  background: var(--color-bg);
`;

const Body = styled.div`
  display: grid;
  grid-template-columns: ${({ $collapsed }) =>
      $collapsed
        ? "var(--layout-sidebar-collapsed)"
        : "var(--layout-sidebar-width)"} minmax(0, 1fr);

  @media (max-width: 720px) {
    grid-template-columns: var(--layout-sidebar-collapsed) minmax(0, 1fr);
  }
`;

const Content = styled.main`
  width: 100%;
  max-width: var(--layout-content-max-width);
  min-width: 0;
  margin-inline: auto;
  padding: var(--space-page) var(--space-page) calc(var(--space-xl) * 2);

  @media (max-width: 720px) {
    padding: var(--space-xl) var(--space-grid);
  }
`;

export default function AppLayout({
  userName,
  roleLabel,
  avatarSrc,
  onNotifications,
  hasUnreadNotifications,
  onProfile,
  onLogout,
  menuItems,
  activePath,
  children,
}) {
  const [collapsed, setCollapsed] = useState(false);
  const sidebarId = useId();

  return (
    <Layout>
      <AppHeader
        userName={userName}
        roleLabel={roleLabel}
        avatarSrc={avatarSrc}
        onNotifications={onNotifications}
        hasUnreadNotifications={hasUnreadNotifications}
        onProfile={onProfile}
        onLogout={onLogout}
      />

      <Body $collapsed={collapsed}>
        <Sidebar
          id={sidebarId}
          items={menuItems}
          activePath={activePath}
          collapsed={collapsed}
          onToggle={() => setCollapsed((current) => !current)}
        />
        <Content>{children}</Content>
      </Body>
    </Layout>
  );
}
