import styled from "styled-components";
import Card from "../components/display/Card";
import BrandLogo from "../components/layout/BrandLogo";
import ThemeToggleButton from "../components/layout/ThemeToggleButton";

const Page = styled.div`
  display: flex;
  flex-direction: column;
  min-height: 100dvh;
  background: linear-gradient(
    155deg,
    var(--color-surface) 36%,
    var(--color-bg) 75%,
    var(--color-lavender)
  );
`;

const Header = styled.header`
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: var(--layout-header-height);
  padding-inline: var(--space-page);
  border-block-end: 1px solid var(--color-line);
  background: var(--color-surface);

  @media (max-width: 720px) {
    padding-inline: var(--space-lg);
  }
`;

const Content = styled.main`
  display: grid;
  flex: 1;
  align-content: center;
  gap: var(--space-xl);
  width: 100%;
  max-width: var(--layout-content-max-width);
  padding: var(--space-xl);
  margin-inline: auto;

  @media (min-width: 880px) {
    grid-template-columns: ${({ $split }) =>
      $split
        ? "minmax(0, 1fr) minmax(0, 0.94fr)"
        : "minmax(0, var(--layout-dialog-max-width))"};
    justify-content: center;
  }
`;

const Panel = styled(Card)`
  display: grid;
  gap: var(--space-lg);
  min-width: 0;
  padding: var(--space-xl);
  border-radius: var(--radius-auth-card);
`;

const Description = styled.p`
  margin-block-start: var(--space-xs);
  color: var(--color-text-muted);
`;

export default function AuthLayout({
  title,
  description,
  aside,
  footer,
  children,
}) {
  return (
    <Page>
      <Header aria-label="TeamWell">
        <BrandLogo />
        <ThemeToggleButton />
      </Header>
      <Content $split={Boolean(aside)}>
        {aside}
        <Panel>
          <header>
            <h1>{title}</h1>
            {description && <Description>{description}</Description>}
          </header>
          {children}
          {footer && <footer>{footer}</footer>}
        </Panel>
      </Content>
    </Page>
  );
}
