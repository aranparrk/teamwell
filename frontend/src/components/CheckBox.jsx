import styled from "styled-components";

const Label = styled.label`
  display: inline-flex;
  align-items: center;
  gap: 8px;

  input {
    width: 16px;
    height: 16px;
    margin: 0;
    accent-color: var(--brand);
  }
`;

export default function CheckBox({ children, ...inputProps }) {
  return (
    <Label>
      <input {...inputProps} type="checkbox" />
      {children}
    </Label>
  );
}
