import styled from "styled-components";
import { Search } from "lucide-react";
import Icon from "../Icon";
import Input from "./Input";

const Wrapper = styled.div`
  position: relative;
  width: 100%;
  min-width: 0;
`;

const StyledSearchInput = styled(Input)`
  border-radius: var(--radius-nav-control);

  &::placeholder {
    color: var(--color-text-caption);
  }

  padding-inline-start: calc(
    var(--space-md) + var(--icon-sm) + var(--space-sm)
  );
`;

const SearchIcon = styled(Icon)`
  position: absolute;
  top: 50%;
  inset-inline-start: var(--space-md);
  transform: translateY(-50%);

  color: var(--color-text-subtle);
  pointer-events: none;
`;

export default function SearchInput({
  placeholder = "검색어를 입력해 주세요.",
  ...props
}) {
  return (
    <Wrapper>
      <SearchIcon icon={Search} size="sm" />

      <StyledSearchInput
        aria-label={props.id || props["aria-labelledby"] ? undefined : "검색"}
        placeholder={placeholder}
        {...props}
        type="search"
      />
    </Wrapper>
  );
}
