import { useEffect, useRef } from "react";
import { ChevronDown } from "lucide-react";
import styled from "styled-components";
import Icon from "../Icon";
import Button from "../form/Button";

const Details = styled.details`
  position: relative;
  display: inline-block;
`;

const Trigger = styled.summary`
  display: inline-flex;
  align-items: center;
  gap: var(--space-sm);
  min-height: var(--layout-input-height);
  padding: var(--space-xs) var(--space-md);
  border: 1px solid var(--color-line);
  border-radius: var(--radius-sm);
  background: var(--color-surface);
  list-style: none;
  font-weight: var(--font-weight-semibold);
  cursor: pointer;

  &::-webkit-details-marker {
    display: none;
  }

  &:hover {
    background: var(--color-lavender);
  }
`;

const Actions = styled.div`
  position: absolute;
  z-index: 3;
  inset-block-start: calc(100% + var(--space-xs));
  inset-inline-end: 0;
  display: grid;
  min-inline-size: max(100%, 128px);
  padding: var(--space-xs);
  border: 1px solid var(--color-line);
  border-radius: var(--radius-sm);
  background: var(--color-surface);
  box-shadow: var(--shadow-card);

  button {
    justify-content: flex-start;
  }
`;

export default function Dropdown({ label, items }) {
  const details = useRef(null);
  const trigger = useRef(null);

  function closeAndFocus() {
    details.current.open = false;
    trigger.current.focus();
  }

  useEffect(() => {
    function closeOutside(event) {
      if (!details.current.contains(event.target)) details.current.open = false;
    }

    document.addEventListener("pointerdown", closeOutside);
    return () => document.removeEventListener("pointerdown", closeOutside);
  }, []);

  return (
    <Details
      ref={details}
      onBlur={(event) => {
        if (!event.currentTarget.contains(event.relatedTarget)) {
          event.currentTarget.open = false;
        }
      }}
      onKeyDown={(event) => {
        if (event.key === "Escape" && details.current.open) {
          event.stopPropagation();
          closeAndFocus();
        }
      }}
    >
      <Trigger ref={trigger}>
        {label}
        <Icon icon={ChevronDown} size="sm" />
      </Trigger>

      <Actions>
        {items.map(({ id, label: itemLabel, icon, disabled, onSelect }) => (
          <Button
            key={id ?? itemLabel}
            variant="ghost"
            size="sm"
            disabled={disabled}
            leftIcon={icon && <Icon icon={icon} />}
            onClick={() => {
              closeAndFocus();
              onSelect();
            }}
          >
            {itemLabel}
          </Button>
        ))}
      </Actions>
    </Details>
  );
}
