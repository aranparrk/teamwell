import { useState } from "react";
import styled from "styled-components";
import { Eye, EyeOff } from "lucide-react";
import Input from "./Input";
import IconButton from "./IconButton";

const InputWrapper = styled.div`
  position: relative;
  width: 100%;
  min-width: 0;
`;

const StyledPasswordInput = styled(Input)`
  padding-inline-end: calc(var(--layout-button-sm-height) + var(--space-md));
`;

const ToggleButton = styled(IconButton)`
  position: absolute;
  inset-block: 0;
  inset-inline-end: var(--space-xs);
  block-size: var(--button-height);
  margin-block: auto;
`;

export default function PasswordInput({ disabled = false, ...props }) {
  const [visible, setVisible] = useState(false);

  return (
    <InputWrapper>
      <StyledPasswordInput
        {...props}
        type={visible ? "text" : "password"}
        disabled={disabled}
      />

      <ToggleButton
        disabled={disabled}
        onClick={() => setVisible((prev) => !prev)}
        label={visible ? "비밀번호 숨기기" : "비밀번호 표시"}
        icon={visible ? EyeOff : Eye}
        iconSize="menu"
        size="sm"
      />
    </InputWrapper>
  );
}
