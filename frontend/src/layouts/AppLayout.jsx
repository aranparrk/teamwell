import styled from "styled-components";
import AppHeader from "../components/AppHeader";
import Sidebar from "../components/Sidebar";

const Layout = styled.div`
  min-height: 100dvh;
  display: grid;
  grid-template-rows: auto 1fr;
  background-color: #f8faff;
  text-align: left;
`;

const Body = styled.div`
  display: grid;
  grid-template-columns: 220px minmax(0, 1fr);

  @media (max-width: 720px) {
    grid-template-columns: minmax(0, 1fr);
    grid-template-rows: auto 1fr;
  }
`;

const Content = styled.main`
  min-width: 0;
  padding: 24px;
`;

export default function AppLayout({
  userName,
  roleLabel,
  onLogout,
  menuItems,
  activePath,
  children,
}) {
  return (
    <Layout>
      <AppHeader
        userName={userName}
        roleLabel={roleLabel}
        onLogout={onLogout}
      />

      <Body>
        <Sidebar items={menuItems} activePath={activePath} />
        <Content>{children}</Content>
      </Body>
    </Layout>
  );
}
