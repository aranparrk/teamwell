import { useState } from "react";
import { ChevronLeft, ChevronRight } from "lucide-react";
import styled from "styled-components";
import IconButton from "../form/IconButton";
import SearchInput from "../form/SearchInput";
import Icon from "../Icon";

const Side = styled.aside`
  position: sticky;
  z-index: 4;
  top: var(--layout-header-height);
  display: flex;
  flex-direction: column;
  align-self: start;
  height: calc(100dvh - var(--layout-header-height));
  min-width: 0;
  padding: var(--space-section) var(--space-lg) var(--space-panel);
  border-inline-end: 1px solid var(--color-line);
  background: var(--color-surface);

  @media (max-width: 720px) {
    padding-inline: var(--space-md);
  }
`;

const Nav = styled.nav`
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: var(--space-xs);
  min-height: 0;
  padding: var(--space-xs);
  margin: calc(-1 * var(--space-xs));
  overflow-y: auto;
`;

const Toggle = styled(IconButton)`
  position: absolute;
  inset-block-start: var(--space-xl);
  inset-inline-end: calc(-1 * var(--space-md));
  width: var(--space-xl);
  min-height: var(--space-xl);
  border: 1px solid var(--color-line);
  border-radius: var(--radius-full);
  background: var(--color-surface);

  @media (max-width: 720px) {
    display: none;
  }
`;

const MenuLabel = styled.p`
  margin: var(--space-xl) var(--space-sm) var(--space-sm);
  color: var(--color-text-subtle);
  font-family: var(--font-family-number);
  font-size: var(--font-size-micro);
  line-height: var(--line-height-subtitle);
  font-weight: var(--font-weight-bold);
  letter-spacing: var(--letter-spacing-uppercase);
`;

const MenuControls = styled.div`
  @media (max-width: 720px) {
    display: none;
  }
`;

const MenuText = styled.span`
  flex: 1;

  @media (max-width: 720px) {
    display: none;
  }
`;

const MenuLink = styled.a`
  display: flex;
  align-items: center;
  justify-content: ${({ $collapsed }) => ($collapsed ? "center" : "flex-start")};
  gap: calc(var(--space-md) - 1px);
  min-height: var(--layout-menu-height);
  padding-inline: calc(var(--space-md) - 1px);
  border-radius: var(--radius-nav-control);
  color: var(--color-text-caption);
  font-size: var(--font-size-menu);
  font-weight: var(--font-weight-medium);

  @media (min-width: 721px) {
    &[data-filtered="true"] {
      display: none;
    }
  }

  &:hover {
    background: var(--color-bg);
    color: var(--color-text);
  }

  &[aria-current="page"] {
    background: var(--color-lavender);
    color: var(--color-brand);
    font-weight: var(--font-weight-bold);
  }

  @media (max-width: 720px) {
    justify-content: center;
    padding-inline: 0;
  }
`;

const Initial = styled.span`
  display: ${({ $collapsed }) => ($collapsed ? "inline" : "none")};

  @media (max-width: 720px) {
    display: inline;
  }
`;

const Missing = styled.p`
  padding: var(--space-sm);
  color: var(--color-text-muted);

  @media (max-width: 720px) {
    display: none;
  }
`;

export default function Sidebar({
  id,
  items = [],
  activePath,
  collapsed = false,
  onToggle,
}) {
  const [query, setQuery] = useState("");
  const keyword = query.trim().toLowerCase();
  const matches = (label) => label.toLowerCase().includes(keyword);

  return (
    <Side>
      {onToggle && (
        <Toggle
          icon={collapsed ? ChevronRight : ChevronLeft}
          label={collapsed ? "사이드바 펼치기" : "사이드바 접기"}
          aria-expanded={!collapsed}
          aria-controls={id}
          onClick={() => {
            setQuery("");
            onToggle();
          }}
        />
      )}

      {!collapsed && (
        <MenuControls>
          <SearchInput
            aria-label="메뉴 검색"
            placeholder="메뉴 검색"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
          />
          <MenuLabel aria-hidden="true">MENU</MenuLabel>
        </MenuControls>
      )}

      <Nav id={id} aria-label="주 메뉴">
        {items.map(({ label, href, icon, onClick }) => (
          <MenuLink
            key={href}
            href={href}
            onClick={onClick}
            aria-current={href === activePath ? "page" : undefined}
            aria-label={label}
            title={label}
            $collapsed={collapsed}
            data-filtered={!matches(label)}
          >
            {icon ? (
              <Icon icon={icon} size="menu" />
            ) : (
              <Initial $collapsed={collapsed} aria-hidden="true">
                {Array.from(label)[0]}
              </Initial>
            )}
            {!collapsed && <MenuText>{label}</MenuText>}
          </MenuLink>
        ))}
        {items.length > 0 && !items.some(({ label }) => matches(label)) && (
          <Missing>검색 결과가 없어요.</Missing>
        )}
      </Nav>
    </Side>
  );
}
