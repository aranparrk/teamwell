import styled from "styled-components";
import Icon from "../Icon";
import Button from "./Button";

const SquareButton = styled(Button)`
  inline-size: var(--button-height);
  padding: 0;
`;

export default function IconButton({
  icon,
  label,
  iconSize,
  iconColor,
  variant = "ghost",
  ...props
}) {
  return (
    <SquareButton {...props} aria-label={label} variant={variant}>
      <Icon icon={icon} size={iconSize} color={iconColor} />
    </SquareButton>
  );
}
