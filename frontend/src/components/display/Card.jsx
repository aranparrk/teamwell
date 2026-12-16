import styled from "styled-components";

const Container = styled.div`
  min-width: 0;
  --card-padding: var(--space-card);
  padding: var(--card-padding);
  border: 1px solid var(--color-panel-line);
  border-radius: var(--radius-card);
  background: var(--color-surface);
  box-shadow: var(--shadow-card);
`;

const Header = styled.div`
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-sm);
  min-height: var(--icon-md);
  margin-block-end: var(--space-lg);
`;

const Title = styled.h2`
  color: var(--color-text-strong);
  font-size: var(--font-size-subtitle);
  line-height: var(--line-height-subtitle);
  font-weight: var(--font-weight-regular);
`;

export default function Card({ title, actions, children, ...props }) {
  return (
    <Container {...props}>
      {(title || actions) && (
        <Header>
          {title && <Title>{title}</Title>}
          {actions}
        </Header>
      )}
      {children}
    </Container>
  );
}
