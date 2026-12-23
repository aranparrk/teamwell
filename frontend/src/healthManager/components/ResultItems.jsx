import styled from "styled-components";
import { compareWithReference } from "../rules";

const COMPARISONS = {
  HIGH: { label: "참고치보다 높음", color: "var(--color-error-text)" },
  LOW: { label: "참고치보다 낮음", color: "var(--color-error-text)" },
  IN_RANGE: { label: "참고치 안", color: "var(--color-success-text)" },
  UNKNOWN: { label: "참고치 없음", color: "var(--color-text-muted)" },
};

const List = styled.ul`
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: var(--space-sm);
  margin: 0;
  padding: 0;
  list-style: none;
`;

const Item = styled.li`
  display: grid;
  padding: var(--space-md) var(--space-grid);
  border: 1px solid var(--color-line);
  border-radius: var(--radius-md);
  background-color: var(--color-surface);
  color: var(--color-text-muted);
  font-size: var(--font-size-caption);

  strong {
    color: var(--color-text-strong);
    font-family: var(--font-family-number);
    font-size: var(--font-size-num-lg);
    line-height: var(--line-height-display);
  }

  em {
    color: ${({ $color }) => $color};
    font-style: normal;
    font-weight: var(--font-weight-semibold);
  }
`;

// 수치 옆에는 판정처럼 보이는 말을 쓰지 않고 참고치와 비교한 사실만 적어요.
// 서버는 수치(numericValue)나 글자 값(textValue) 중 하나만 줄 수 있어서, 글자 값은 비교하지 않아요.
export default function ResultItems({ items }) {
  return (
    <List>
      {items.map((item) => {
        const comparison = COMPARISONS[compareWithReference(item)];
        return (
          <Item key={item.itemCode} $color={comparison.color}>
            <span>{item.itemName}</span>
            <span>
              <strong>{item.numericValue ?? item.textValue ?? "-"}</strong>{" "}
              {item.unit}
            </span>
            <em>{comparison.label}</em>
            <span>참고치 {item.referenceRange ?? "-"}</span>
          </Item>
        );
      })}
    </List>
  );
}
