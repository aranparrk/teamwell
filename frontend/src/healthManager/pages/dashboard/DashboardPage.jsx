import { useEffect, useState } from "react";
import styled from "styled-components";
import { getErrorMessage } from "../../../api/errorMessage";
import { getHealthDashboard } from "../../../api/healthDashboardApi";
import Alert from "../../../components/feedback/Alert";
import ErrorState from "../../../components/feedback/ErrorState";
import Spinner from "../../../components/feedback/Spinner";
import PageHeader from "../../../components/layout/PageHeader";
import SelectField from "../../components/SelectField";
import SummaryCards from "../../components/SummaryCards";
import { Card, Muted, Row, Stack, TextLink } from "../../components/ui";
import { PATHS } from "../../paths";
import { COUNTED_FOLLOW_UP_STATUSES, FOLLOW_UP_STATUSES } from "../../rules";
import { getYearOptions } from "../examResults/examResultLabels";
import FollowUpProgressCard from "./FollowUpProgressCard";
import RecentGuidanceCard from "./RecentGuidanceCard";

const Columns = styled.div`
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(300px, 100%), 1fr));
  gap: var(--space-lg);
`;

const FOLLOW_UP_KEYS = {
  PENDING: "pending",
  IN_PROGRESS: "inProgress",
  COMPLETED: "completed",
};

/** 서버의 관리 완료율(0~1, 대상이 없으면 null)을 화면 숫자로 바꿔요. */
function formatRate(rate) {
  return rate == null ? "-" : Math.round(rate * 100);
}

function DashboardBody({ data, examYear }) {
  const statusCounts = COUNTED_FOLLOW_UP_STATUSES.map((status) => ({
    status,
    label: FOLLOW_UP_STATUSES[status].label,
    color: FOLLOW_UP_STATUSES[status].color,
    count: data.followUp[FOLLOW_UP_KEYS[status]],
  }));
  const followUpTotal = statusCounts.reduce((sum, { count }) => sum + count, 0);

  return (
    <>
      <SummaryCards
        items={[
          { label: "정기검진 대상자", value: data.assignmentCount, unit: "명" },
          { label: "결과지 미제출", value: data.notSubmittedCount, unit: "명" },
          { label: "검수 대기", value: data.pendingReviewCount, unit: "건" },
          {
            label: "추출 확인 필요",
            value: data.needsCheckCount,
            unit: "건",
            alert: data.needsCheckCount > 0,
          },
          { label: "사후관리 대상", value: followUpTotal, unit: "명" },
          {
            label: "관리 완료율",
            value: formatRate(data.completionRate),
            unit: data.completionRate == null ? undefined : "%",
          },
          {
            label: "미발송 안내 초안",
            value: data.unsentDraftCount,
            unit: "건",
          },
          {
            label: "7일 넘게 안 읽은 안내",
            value: data.unreadOver7DaysCount,
            unit: "건",
            alert: data.unreadOver7DaysCount > 0,
          },
        ]}
      />

      <Columns>
        <FollowUpProgressCard statusCounts={statusCounts} />

        <Card title="해야 할 일">
          <Stack $gap="sm">
            <Row $justify="space-between">
              <span>검수를 기다리는 결과지 {data.pendingReviewCount}건</span>
              <TextLink to={PATHS.EXAM_RESULTS}>결과지 확인</TextLink>
            </Row>
            <Row $justify="space-between">
              <span>아직 보내지 않은 안내 초안 {data.unsentDraftCount}건</span>
              <TextLink to={PATHS.AI_REVIEW}>초안 검토</TextLink>
            </Row>
            <Row $justify="space-between">
              <span>
                안내 후 7일이 지나도 안 읽은 직원 {data.unreadOver7DaysCount}건
              </span>
              <TextLink
                to={`${PATHS.GUIDANCE}?unreadOver7Days=true&from=${examYear}-01-01`}
              >
                다시 안내
              </TextLink>
            </Row>
            <Muted>
              퇴사한 직원은 숫자에 들어가지 않아요. 7일은 마지막으로 보낸
              안내부터 세요.
            </Muted>
          </Stack>
        </Card>
      </Columns>

      <RecentGuidanceCard rows={data.recentGuidances} />
    </>
  );
}

export default function DashboardPage() {
  const [thisYear] = useState(() => new Date().getFullYear());
  const [examYear, setExamYear] = useState(String(thisYear));
  const [state, setState] = useState({ status: "loading" });
  const [reloadCount, setReloadCount] = useState(0);

  useEffect(() => {
    let ignore = false;
    getHealthDashboard(Number(examYear))
      .then((data) => {
        if (!ignore) setState({ status: "ready", data });
      })
      .catch((error) => {
        if (!ignore) setState({ status: "error", error });
      });
    return () => {
      ignore = true;
    };
  }, [examYear, reloadCount]);

  return (
    <Stack>
      <PageHeader title="보건관리 대시보드" />

      <Alert>
        업무에 필요한 건강정보만 볼 수 있어요. 개별 건강정보를 열어 보면 기록이
        남습니다.
      </Alert>

      <Row>
        <SelectField
          label="검진 연도"
          value={examYear}
          onChange={(value) => {
            setExamYear(value);
            setState({ status: "loading" });
          }}
          options={getYearOptions(thisYear).map((year) => ({
            value: String(year),
            label: `${year}년`,
          }))}
        />
      </Row>

      {state.status === "loading" && (
        <Spinner label="대시보드를 불러오고 있어요." />
      )}
      {state.status === "error" && (
        <ErrorState
          title="대시보드를 불러오지 못했어요."
          description={getErrorMessage(state.error)}
          onRetry={() => {
            setState({ status: "loading" });
            setReloadCount((count) => count + 1);
          }}
        />
      )}
      {state.status === "ready" && (
        <DashboardBody data={state.data} examYear={examYear} />
      )}
    </Stack>
  );
}
