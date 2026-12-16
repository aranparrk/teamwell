import styled from "styled-components";

const StyledIcon = styled.svg`
  display: inline-block;
  flex-shrink: 0;
  inline-size: var(--icon-size);
  block-size: var(--icon-size);
  color: var(--icon-color, inherit);
  stroke-width: var(--icon-stroke-width);
  vertical-align: middle;
`;

const sizes = {
  sm: "var(--icon-sm)",
  menu: "var(--icon-menu)",
  md: "var(--icon-md)",
  lg: "var(--icon-lg)",
  inherit: "var(--button-icon-size, var(--icon-md))",
};

export default function Icon({
  icon,
  size = "inherit",
  color,
  label,
  style,
  ...props
}) {
  return (
    <StyledIcon
      {...props}
      as={icon}
      role={label ? "img" : undefined}
      aria-label={label}
      aria-hidden={label ? undefined : true}
      focusable="false"
      style={{
        ...style,
        "--icon-size": sizes[size] ?? sizes.md,
        "--icon-color": color,
      }}
    />
  );
}
