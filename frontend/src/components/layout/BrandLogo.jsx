import { Link } from "react-router";
import styled from "styled-components";
import darkLogo from "../../assets/team-well_dark_transparent.png";
import lightLogo from "../../assets/team-well_light_transparent.png";
import { useTheme } from "../../theme/ThemeContext";

const HomeLink = styled(Link)`
  display: block;
`;

const Image = styled.img`
  display: block;
  width: auto;
  height: var(--layout-logo-height);

  @media (max-width: 720px) {
    height: var(--layout-logo-height-compact);
  }
`;

export default function BrandLogo() {
  const { theme } = useTheme();

  return (
    <HomeLink to="/">
      <Image
        src={theme === "dark" ? darkLogo : lightLogo}
        width="2928"
        height="682"
        alt="TeamWell"
      />
    </HomeLink>
  );
}
