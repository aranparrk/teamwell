import { Link } from "react-router";
import styled from "styled-components";
import CommonCard from "../../components/display/Card";

// 보건 담당자 화면에서만 쓰는 작은 스타일 조각이에요. 값은 공통 디자인 변수만 써요.

export const Stack = styled.div`
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: ${({ $gap = "lg" }) => `var(--space-${$gap})`};
`;

export const Row = styled.div`
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: ${({ $justify = "flex-start" }) => $justify};
  gap: var(--space-sm);
`;

export const Card = styled(CommonCard)`
  /* 좁은 칸에서 한글 이름이 글자 중간에 끊기지 않게 해요. */
  word-break: keep-all;
`;

// 크기와 굵기는 공통 h3 값을 그대로 써요.
export const SectionTitle = styled.h3``;

export const Muted = styled.p`
  color: var(--color-text-muted);
  font-size: var(--font-size-caption);
  line-height: var(--line-height-caption);
  /* 공통 표는 줄을 바꾸지 않아서, 표 안의 긴 메모가 잘리지 않게 해요. */
  white-space: normal;
`;

export const Body = styled.p`
  font-size: var(--font-size-body-long);
  line-height: var(--line-height-body-long);
  white-space: pre-line;
`;

// 앱 안 화면으로 가는 글자 링크예요. 주소는 to로 넘겨요.
export const TextLink = styled(Link)`
  color: var(--color-brand);
  font-weight: var(--font-weight-medium);
`;

export const NameButton = styled.button`
  padding: 0;
  border: 0;
  background: none;
  text-align: left;
  text-decoration: underline;
  text-decoration-color: var(--color-violet);
  text-underline-offset: var(--space-xs);

  &:hover {
    color: var(--color-brand);
  }
`;
