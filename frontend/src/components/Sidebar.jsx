import styled from "styled-components";

const Nav = styled.nav`
  display: grid;
  align-content: start;
  gap: 4px;
  padding: 16px;
  border-right: 1px solid var(--line, #e7e3f1);
  background-color: #fff;

  @media (max-width: 720px) {
    border-right: 0;
    border-bottom: 1px solid var(--line, #e7e3f1);
  }
`;

const MenuLink = styled.a`
  padding: 10px 12px;
  border-radius: 8px;
  color: var(--navy, #211746);
  text-decoration: none;
  transition: background-color 150ms ease;

  &:hover {
    background-color: #f5f2fc;
  }

  &[aria-current="page"] {
    background-color: var(--lavender, #f0ebff);
    color: var(--brand);
    font-weight: 700;
  }

  &:focus-visible {
    outline: 2px solid var(--brand);
    outline-offset: 2px;
  }
`;

export default function Sidebar({ items, activePath }) {
  return (
    <Nav aria-label="주 메뉴">
      {items.map(({ label, href }) => (
        <MenuLink
          key={href}
          href={href}
          aria-current={href === activePath ? "page" : undefined}
        >
          {label}
        </MenuLink>
      ))}
    </Nav>
  );
}
