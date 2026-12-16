import { useId, useRef, useState } from "react";
import styled from "styled-components";
import Button from "../form/Button";

const TabList = styled.div`
  display: flex;
  gap: var(--space-xs);
  overflow-x: auto;
  border-block-end: 1px solid var(--color-line);

  button {
    min-height: 0;
    padding: calc(var(--space-sm) + 2px) var(--space-grid);
    color: var(--color-text-caption);
    font-size: var(--font-size-caption);
    font-weight: var(--font-weight-regular);
    border: 0;
    border-radius: 0;
    border-block-end: 2px solid transparent;
  }

  [aria-selected="true"] {
    border-block-end-color: var(--color-brand);
    color: var(--color-brand);
    font-weight: var(--font-weight-bold);
  }
`;

const Panel = styled.div`
  padding-block-start: var(--space-grid);
`;

export default function Tabs({ items, label, value, defaultValue, onChange }) {
  const id = useId();
  const tabList = useRef(null);
  const [selected, setSelected] = useState(defaultValue);
  const enabled = items.filter(({ disabled }) => !disabled);
  const active =
    enabled.find((item) => item.value === (value ?? selected)) ?? enabled[0];

  function select(next) {
    if (next.value === active?.value) return;
    setSelected(next.value);
    onChange?.(next.value);
  }

  function handleKeyDown(event, item) {
    const current = enabled.indexOf(item);
    let next;

    switch (event.key) {
      case "ArrowRight":
        next = enabled[(current + 1) % enabled.length];
        break;
      case "ArrowLeft":
        next = enabled[(current + enabled.length - 1) % enabled.length];
        break;
      case "Home":
        next = enabled[0];
        break;
      case "End":
        next = enabled.at(-1);
        break;
      default:
        return;
    }

    event.preventDefault();
    tabList.current.children[items.indexOf(next)].focus();
    select(next);
  }

  return (
    <>
      <TabList ref={tabList} role="tablist" aria-label={label}>
        {items.map((item, index) => (
          <Button
            key={item.value}
            variant="ghost"
            id={`${id}-tab-${index}`}
            role="tab"
            aria-selected={item === active}
            aria-controls={`${id}-panel-${index}`}
            tabIndex={item === active ? 0 : -1}
            disabled={item.disabled}
            onClick={() => select(item)}
            onKeyDown={(event) => handleKeyDown(event, item)}
          >
            {item.label}
          </Button>
        ))}
      </TabList>

      {items.map((item, index) => (
        <Panel
          key={item.value}
          id={`${id}-panel-${index}`}
          role="tabpanel"
          aria-labelledby={`${id}-tab-${index}`}
          tabIndex={item === active ? 0 : undefined}
          hidden={item !== active}
        >
          {item.content}
        </Panel>
      ))}
    </>
  );
}
