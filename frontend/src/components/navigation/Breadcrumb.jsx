import styled from "styled-components";

const Trail = styled.ol`
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-xs);
  margin: 0;
  padding: 0;
  list-style: none;
  color: var(--color-text-caption);
  font-size: var(--font-size-caption);
  line-height: var(--line-height-caption);

  li {
    display: inline-flex;
    align-items: center;
    gap: var(--space-xs);
    overflow-wrap: anywhere;
  }

  a:hover {
    text-decoration: underline;
  }

  [aria-hidden="true"] {
    color: var(--color-text-subtle);
  }
`;

export default function Breadcrumb({ items, label = "현재 위치" }) {
  return (
    <nav aria-label={label}>
      <Trail role="list">
        {items.map(({ href, label: itemLabel, onClick }, index) => (
          <li key={href ?? itemLabel}>
            {index > 0 && <span aria-hidden="true">/</span>}
            {index === items.length - 1 ? (
              <span aria-current="page">{itemLabel}</span>
            ) : href ? (
              <a href={href} onClick={onClick}>
                {itemLabel}
              </a>
            ) : (
              <span>{itemLabel}</span>
            )}
          </li>
        ))}
      </Trail>
    </nav>
  );
}
