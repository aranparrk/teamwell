import { useSearchParams } from "react-router";
import PageHeader from "../../../components/layout/PageHeader";
import Tabs from "../../../components/navigation/Tabs";
import { usePageBreadcrumbs } from "../../../routes/usePageBreadcrumbs";
import CurrentExamResults from "./CurrentExamResults";
import PreviousExamResults from "./PreviousExamResults";

/** 검진 결과 및 이력(EMP-01, /me/exams). 현재 직장과 이전 직장(?tab=previous)의 본인 결과를 탭으로 나눈다. */
export default function ExamResultListPage() {
  const title = "검진 결과 및 이력";
  const breadcrumbs = usePageBreadcrumbs(title);
  const [searchParams, setSearchParams] = useSearchParams();
  const tab = searchParams.get("tab") === "previous" ? "previous" : "current";

  // Tabs는 숨긴 탭의 내용도 그리므로, 고른 탭의 목록만 넘겨 필요 없는 조회와 열람 기록을 막는다.
  return (
    <>
      <PageHeader title={title} breadcrumbs={breadcrumbs} />
      <Tabs
        label="검진 결과 구분"
        value={tab}
        onChange={(next) =>
          setSearchParams(next === "previous" ? { tab: next } : {}, {
            replace: true,
          })
        }
        items={[
          {
            value: "current",
            label: "현재 직장",
            content: tab === "current" && <CurrentExamResults />,
          },
          {
            value: "previous",
            label: "이전 직장",
            content: tab === "previous" && <PreviousExamResults />,
          },
        ]}
      />
    </>
  );
}
