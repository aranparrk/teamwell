import { Link } from "react-router";
import styled from "styled-components";
import EmptyState from "../components/feedback/EmptyState";

// 헤더 없이 이 안내만 보이는 화면이라 세로로도 가운데에 둔다.
const Page = styled.main`
  display: grid;
  place-items: center;
  min-height: 100dvh;
`;

export default function NotFoundPage() {
  return (
    <Page>
      <EmptyState
        title="페이지를 찾을 수 없어요."
        description="주소를 다시 확인해 주세요."
        action={<Link to="/">첫 화면으로</Link>}
      />
    </Page>
  );
}
