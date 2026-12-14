import styled from "styled-components";

const Header = styled.header`
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 20px;
  text-align: left;
`;

const Title = styled.h1`
  margin: 0;
  font-size: 1.5rem;
  font-weight: 700;
`;

export default function PageHeader({ title, actions }) {
  return (
    <Header>
      <Title>{title}</Title>
      {actions}
    </Header>
  );
}
