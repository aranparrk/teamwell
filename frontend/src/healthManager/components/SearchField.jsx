import styled from "styled-components";
import SearchInput from "../../components/form/SearchInput";

const Field = styled.div`
  width: 260px;
  max-width: 100%;
`;

export default function SearchField({ value, onChange }) {
  return (
    <Field>
      <SearchInput
        aria-label="이름 또는 부서 검색"
        placeholder="이름 또는 부서 검색"
        value={value}
        onChange={(event) => onChange(event.target.value)}
      />
    </Field>
  );
}
