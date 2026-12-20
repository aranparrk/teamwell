import { useState } from "react";
import { ChevronDown, ChevronLeft, ChevronRight } from "lucide-react";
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

const MenuButton = styled(MenuLink).attrs({ as: "button", type: "button" })`
  width: 100%;
  border: 0;
  background: none;
  font-family: inherit;
  text-align: start;
  cursor: pointer;

  &[data-active="true"] {
    color: var(--color-brand);
    font-weight: var(--font-weight-bold);
  }
`;

const Chevron = styled.span`
  display: inline-flex;
  transform: rotate(${({ $open }) => ($open ? "180deg" : "0deg")});

  @media (max-width: 720px) {
    display: none;
  }
`;

const Group = styled.div`
  display: flex;
  flex-direction: column;
  gap: var(--space-xs);

  @media (min-width: 721px) {
    &[data-filtered="true"] {
      display: none;
    }
  }
`;

const SubList = styled.div`
  display: flex;
  flex-direction: column;
  gap: var(--space-xs);
`;

const SubLink = styled(MenuLink)`
  padding-inline-start: calc(var(--space-md) * 3 + var(--space-sm));
  font-weight: var(--font-weight-regular);
`;

const Missing = styled.p`
  padding: var(--space-sm);
  color: var(--color-text-muted);

  @media (max-width: 720px) {
    display: none;
  }
`;

/**
 * 왼쪽 메뉴. 하위 메뉴가 있는 항목은 눌러서 펼치고 접는다.
 *
 * @param {{
 *   id?: string,
 *   items?: {
 *     label: string,
 *     href?: string,
 *     icon?: import("react").ComponentType,
 *     onClick?: (event: MouseEvent) => void,
 *     children?: { label: string, href: string, onClick?: (event: MouseEvent) => void }[],
 *   }[],
 *   activePath?: string,
 *   collapsed?: boolean,
 *   onToggle?: () => void,
 * }} props
 * - children가 있는 항목은 링크가 아니라 펼침 버튼이 된다(href는 쓰지 않는다).
 * - activePath가 하위 메뉴의 href와 같으면 그 묶음이 처음부터 펼쳐져 있다.
 * - 사이드바를 접으면 하위 메뉴를 보여 줄 자리가 없어서, 묶음 아이콘은 첫 하위 메뉴로 가는 링크가 된다.
 */
export default function Sidebar({
  id,
  items = [],
  activePath,
  collapsed = false,
  onToggle,
}) {
  const [query, setQuery] = useState("");
  // 사용자가 직접 펼치거나 접은 묶음만 기억한다. 기록이 없으면 현재 화면이 들어 있는 묶음만 펼친다.
  const [openState, setOpenState] = useState({});
  const keyword = query.trim().toLowerCase();
  const searching = keyword !== "";
  const matches = (label) => label.toLowerCase().includes(keyword);
  // 묶음 이름이 맞으면 하위 메뉴를 모두, 아니면 이름이 맞는 하위 메뉴만 보여 준다.
  const visibleChildren = ({ label, children }) =>
    matches(label)
      ? children
      : children.filter((child) => matches(child.label));
  const isVisible = (item) =>
    item.children ? visibleChildren(item).length > 0 : matches(item.label);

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
        {items.map((item, index) => {
          const { label, href, icon, onClick, children } = item;
          const leading = icon ? (
            <Icon icon={icon} size="menu" />
          ) : (
            <Initial $collapsed={collapsed} aria-hidden="true">
              {Array.from(label)[0]}
            </Initial>
          );

          if (!children) {
            return (
              <MenuLink
                key={href}
                href={href}
                onClick={onClick}
                aria-current={href === activePath ? "page" : undefined}
                aria-label={label}
                title={label}
                $collapsed={collapsed}
                data-filtered={!isVisible(item)}
              >
                {leading}
                {!collapsed && <MenuText>{label}</MenuText>}
              </MenuLink>
            );
          }

          const hasActiveChild = children.some(
            (child) => child.href === activePath,
          );

          if (collapsed) {
            const [first] = children;
            return (
              <MenuLink
                key={label}
                href={first.href}
                onClick={first.onClick}
                aria-current={hasActiveChild ? "page" : undefined}
                aria-label={label}
                title={label}
                $collapsed
              >
                {leading}
              </MenuLink>
            );
          }

          const open = searching || (openState[label] ?? hasActiveChild);
          const subListId = `${id}-group-${index}`;
          return (
            <Group key={label} data-filtered={!isVisible(item)}>
              <MenuButton
                aria-expanded={open}
                aria-controls={subListId}
                title={label}
                data-active={hasActiveChild}
                onClick={() =>
                  setOpenState((prev) => ({ ...prev, [label]: !open }))
                }
              >
                {leading}
                <MenuText>{label}</MenuText>
                <Chevron $open={open} aria-hidden="true">
                  <Icon icon={ChevronDown} size="menu" />
                </Chevron>
              </MenuButton>
              {open && (
                <SubList id={subListId}>
                  {(searching ? visibleChildren(item) : children).map(
                    (child) => (
                      <SubLink
                        key={child.href}
                        href={child.href}
                        onClick={child.onClick}
                        aria-current={
                          child.href === activePath ? "page" : undefined
                        }
                        title={child.label}
                      >
                        <Initial aria-hidden="true">
                          {Array.from(child.label)[0]}
                        </Initial>
                        <MenuText>{child.label}</MenuText>
                      </SubLink>
                    ),
                  )}
                </SubList>
              )}
            </Group>
          );
        })}
        {items.length > 0 && !items.some(isVisible) && (
          <Missing>검색 결과가 없어요.</Missing>
        )}
      </Nav>
    </Side>
  );
}
