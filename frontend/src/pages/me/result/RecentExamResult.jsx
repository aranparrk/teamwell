import { useNavigate } from "react-router";
import styled from "styled-components";
import Card from "../../../components/display/Card";
import ErrorState from "../../../components/feedback/ErrorState";
import Skeleton from "../../../components/feedback/Skeleton";
import Button from "../../../components/form/Button";
import { formatExaminedOn, getExamName } from "./examResultView";
import JudgmentBadges from "./JudgmentBadges";
import useMyExamResults from "./useMyExamResults";

const Row = styled.div`
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-md);
`;

const Muted = styled.p`
  color: var(--color-text-muted);
  font-size: var(--font-size-caption);
`;

/** 나의 건강 홈의 최근 검진 결과 카드. 목록 API로 가장 최근 1건만 받아 열람 기록이 남지 않는다. */
export default function RecentExamResult() {
  const navigate = useNavigate();
  const { status, items, errorMessage, reload } = useMyExamResults(1);
  const [latest] = items;

  return (
    <Card
      title="최근 검진 결과"
      actions={
        latest && (
          <Button
            variant="outline"
            size="sm"
            onClick={() => navigate(`/me/exams/results/${latest.submissionId}`)}
          >
            결과 보기
          </Button>
        )
      }
    >
      {status === "loading" && <Skeleton height="var(--layout-input-height)" />}
      {status === "error" && (
        <ErrorState
          title="최근 검진 결과를 불러오지 못했어요."
          description={errorMessage}
          onRetry={reload}
        />
      )}
      {status === "success" &&
        (latest ? (
          <Row>
            <p>{getExamName(latest)}</p>
            <JudgmentBadges judgments={latest.judgments} />
            <Muted>검진일 {formatExaminedOn(latest.examinedOn)}</Muted>
          </Row>
        ) : (
          <Muted>아직 승인된 검진 결과가 없어요.</Muted>
        ))}
    </Card>
  );
}
