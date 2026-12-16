import { LoaderCircle } from "lucide-react";
import styled, { keyframes } from "styled-components";
import Icon from "../Icon";

const rotate = keyframes`
  to {
    transform: rotate(360deg);
  }
`;

const LoadingIcon = styled(Icon)`
  animation: ${rotate} 0.8s linear infinite;

  @media (prefers-reduced-motion: reduce) {
    animation: none;
  }
`;

export default function Spinner({ label = "불러오는 중", ...props }) {
  return <LoadingIcon {...props} icon={LoaderCircle} label={label} />;
}
