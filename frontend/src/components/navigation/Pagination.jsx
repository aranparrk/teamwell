import { ChevronLeft, ChevronRight } from "lucide-react";
import styled from "styled-components";
import Button from "../form/Button";
import IconButton from "../form/IconButton";

const Pages = styled.nav`
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: var(--space-xs);

  [aria-current="page"] {
    background: var(--color-text);
    color: var(--color-surface);
  }
`;

export default function Pagination({
  page,
  totalPages,
  onPageChange,
  label = "페이지 이동",
}) {
  if (totalPages < 2) return null;

  const current = Math.max(1, Math.min(page, totalPages));
  const nearby = Array.from({ length: 3 }, (_, index) => current + index - 1);
  const pages = [...new Set([1, ...nearby, totalPages])].filter(
    (number) => number >= 1 && number <= totalPages,
  );

  return (
    <Pages aria-label={label}>
      <IconButton
        icon={ChevronLeft}
        label="이전 페이지"
        size="sm"
        disabled={current === 1}
        onClick={() => onPageChange(current - 1)}
      />
      {pages.map((number, index) => (
        <PageNumber
          key={number}
          number={number}
          previous={pages[index - 1]}
          current={current}
          onPageChange={onPageChange}
        />
      ))}
      <IconButton
        icon={ChevronRight}
        label="다음 페이지"
        size="sm"
        disabled={current === totalPages}
        onClick={() => onPageChange(current + 1)}
      />
    </Pages>
  );
}

function PageNumber({ number, previous, current, onPageChange }) {
  return (
    <>
      {number - previous > 1 && <span aria-hidden="true">…</span>}
      <Button
        variant="ghost"
        size="sm"
        aria-label={`${number}페이지`}
        aria-current={number === current ? "page" : undefined}
        onClick={() => {
          if (number !== current) onPageChange(number);
        }}
      >
        {number}
      </Button>
    </>
  );
}
