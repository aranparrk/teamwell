import styled from "styled-components";
import Breadcrumb from "../navigation/Breadcrumb";

const Header = styled.header`
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: var(--space-md);
  margin-block-end: var(--space-section);

  h1 {
    font-weight: var(--font-weight-regular);
    line-height: var(--line-height-body);
    letter-spacing: -0.033em;
  }

  nav {
    margin-block-end: calc(var(--space-sm) - 1px);
  }
`;

const Description = styled.p`
  margin-block-start: var(--space-xs);
  color: var(--color-text-muted);
`;

export default function PageHeader({
  title,
  description,
  breadcrumbs,
  actions,
}) {
  return (
    <Header>
      <div>
        {breadcrumbs && <Breadcrumb items={breadcrumbs} />}
        <h1>{title}</h1>
        {description && <Description>{description}</Description>}
      </div>
      {actions}
    </Header>
  );
}
