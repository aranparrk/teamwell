import { useState } from "react";
import { UserRound } from "lucide-react";
import styled from "styled-components";
import Icon from "../Icon";

const AvatarFrame = styled.span`
  display: inline-grid;
  place-items: center;
  flex: none;
  inline-size: ${({ $small }) => ($small ? "var(--icon-lg)" : "calc(var(--icon-lg) + var(--space-md))")};
  aspect-ratio: 1;
  overflow: hidden;
  border-radius: ${({ $rounded }) =>
    $rounded ? "var(--radius-md)" : "var(--radius-full)"};
  background: var(--color-lavender);
  color: var(--color-brand);
  font-weight: var(--font-weight-bold);
`;

const Photo = styled.img`
  inline-size: 100%;
  block-size: 100%;
  object-fit: cover;
`;

export default function Avatar({
  name,
  src,
  size = "md",
  shape = "circle",
  decorative = false,
}) {
  const [failedSrc, setFailedSrc] = useState(null);
  const initials = name
    ?.trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((word) => Array.from(word)[0])
    .join("");

  return (
    <AvatarFrame
      $small={size === "sm"}
      $rounded={shape === "rounded"}
      role={decorative ? undefined : "img"}
      aria-label={decorative ? undefined : name || "사용자"}
      aria-hidden={decorative || undefined}
    >
      {src && src !== failedSrc ? (
        <Photo src={src} alt="" onError={() => setFailedSrc(src)} />
      ) : (
        initials || <Icon icon={UserRound} size="sm" />
      )}
    </AvatarFrame>
  );
}
