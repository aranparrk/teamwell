import { Link } from "react-router";
import EmptyState from "../components/feedback/EmptyState";

export default function NotFoundPage() {
  return (
    <EmptyState
      title="페이지를 찾을 수 없어요."
      description="주소를 다시 확인해 주세요."
      action={<Link to="/">첫 화면으로</Link>}
    />
  );
}
