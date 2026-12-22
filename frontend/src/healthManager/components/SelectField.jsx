import styled from "styled-components";
import Select from "../../components/form/Select";

// 공통 Select는 칸을 가득 채워서, 글자 길이만큼만 차지하게 감싸요.
const Field = styled.div`
  flex: 0 0 auto;
  width: max-content;
  max-width: 100%;
`;

/** options: { value, label } 목록. 첫 항목은 "전체"처럼 거르지 않는 값으로 넣어요. */
export default function SelectField({ label, value, onChange, options }) {
  return (
    <Field>
      <Select
        aria-label={label}
        value={value}
        onChange={(event) => onChange(event.target.value)}
        options={options}
      />
    </Field>
  );
}
