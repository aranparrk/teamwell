import { Construction } from "lucide-react";
import EmptyState from "../components/feedback/EmptyState";
import PageHeader from "../components/layout/PageHeader";
import { usePageBreadcrumbs } from "../routes/usePageBreadcrumbs";

/**
 * 아직 만들지 않은 화면 자리. 담당자가 AppRoutes.jsx에서 이 자리를 실제 화면으로 바꾼다.
 * 실제 화면도 제목·경로는 이 파일처럼 PageHeader + usePageBreadcrumbs로 만든다.
 * @param {{ title: string }} props
 */
export default function PlaceholderPage({ title }) {
  const breadcrumbs = usePageBreadcrumbs(title);

  return (
    <>
      <PageHeader title={title} breadcrumbs={breadcrumbs} />
      <EmptyState
        icon={Construction}
        title="아직 만들지 않은 화면이에요."
        description="담당자가 AppRoutes.jsx에서 이 화면을 실제 화면으로 바꿔 주세요."
      />
    </>
  );
}
