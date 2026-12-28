import { useEffect, useRef } from "react";
import { ArrowDown, ArrowUp, X } from "lucide-react";
import styled from "styled-components";
import IconButton from "../../../components/form/IconButton";
import { formatFileSize } from "./submissionFile";

const List = styled.ol`
  display: grid;
  gap: var(--space-sm);
  margin: 0;
  padding: 0;
  list-style: none;
`;

const Item = styled.li`
  display: flex;
  align-items: center;
  gap: var(--space-md);
  padding: var(--space-sm);
  border: 1px solid var(--color-line);
  border-radius: var(--radius-sm);
`;

const Thumbnail = styled.img`
  inline-size: var(--layout-stat-height);
  block-size: var(--layout-stat-height);
  border-radius: var(--radius-sm);
  object-fit: cover;
`;

const Info = styled.div`
  flex: 1;
  min-width: 0;

  strong {
    display: block;
  }

  span {
    color: var(--color-text-muted);
    font-size: var(--font-size-caption);
  }
`;

const Controls = styled.div`
  display: flex;
  gap: var(--space-xs);
`;

function Preview({ file, alt }) {
  const imageRef = useRef(null);

  // 사진을 빼거나 화면을 떠나면 미리보기 주소를 해제한다.
  useEffect(() => {
    const url = URL.createObjectURL(file);
    imageRef.current.src = url;
    return () => URL.revokeObjectURL(url);
  }, [file]);

  return <Thumbnail ref={imageRef} alt={alt} />;
}

/**
 * 고른 사진 목록. 보이는 순서가 PDF의 쪽 순서다.
 * @param {{ items: { id: number, file: File }[], onChange: (items: { id: number, file: File }[]) => void }} props
 */
export default function PhotoList({ items, onChange }) {
  const move = (index, offset) => {
    const next = [...items];
    [next[index], next[index + offset]] = [next[index + offset], next[index]];
    onChange(next);
  };

  return (
    <List aria-label="고른 사진">
      {items.map(({ id, file }, index) => {
        const page = index + 1;
        return (
          <Item key={id}>
            <Preview file={file} alt={`${page}쪽 미리보기`} />
            <Info>
              <strong>{page}쪽</strong>
              <span>{formatFileSize(file.size)}</span>
            </Info>
            <Controls>
              <IconButton
                icon={ArrowUp}
                label={`${page}쪽 위로`}
                disabled={index === 0}
                onClick={() => move(index, -1)}
              />
              <IconButton
                icon={ArrowDown}
                label={`${page}쪽 아래로`}
                disabled={index === items.length - 1}
                onClick={() => move(index, 1)}
              />
              <IconButton
                icon={X}
                label={`${page}쪽 빼기`}
                onClick={() => onChange(items.filter((item) => item.id !== id))}
              />
            </Controls>
          </Item>
        );
      })}
    </List>
  );
}
