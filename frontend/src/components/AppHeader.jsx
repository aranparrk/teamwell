import styled from "styled-components";
import Button from "./Button";
import teamwellLogo from "../assets/team-well_light_transparent.png";

const Header = styled.header`
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-height: 68px;
  padding: 0px 24px;
  border-bottom: 1px solid var(--line, #e7e3f1);
  background-color: #fff;
`;

const Brand = styled.img`
  display: block;
  width: auto;
  height: 48px;
  object-fit: contain;
`;

const Account = styled.div`
  display: flex;
  align-items: center;
  gap: 12px;

  small {
    margin-left: 8px;
    color: var(--muted, #675f7a);
  }
`;

export default function AppHeader({ userName, roleLabel, onLogout }) {
  return (
    <Header>
      <Brand src={teamwellLogo} alt="TeamWell" />

      <Account>
        <span>
          <strong>{userName}</strong>
          <small>{roleLabel}</small>
        </span>

        {onLogout && (
          <Button variant="secondary" onClick={onLogout}>
            로그아웃
          </Button>
        )}
      </Account>
    </Header>
  );
}
