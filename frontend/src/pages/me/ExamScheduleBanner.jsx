import styled from "styled-components";
import { EXAM_TYPE_LABELS, formatDate, getDaysLeft } from "./examScheduleUtils";

const Banner = styled.section`
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: center;
  gap: var(--space-xl);
  padding: var(--space-xl) var(--space-2xl);
  border-radius: var(--radius-lg);
  background: var(--color-banner);
  color: var(--color-on-banner);
  box-shadow: var(--shadow-card);

  h2 {
    color: inherit;
    font-size: var(--font-size-modal-title);
    line-height: var(--line-height-modal-title);
  }

  @media (max-width: 720px) {
    grid-template-columns: minmax(0, 1fr);
    padding: var(--space-xl);
  }
`;

const Eyebrow = styled.p`
  margin-block-end: var(--space-xs);
  font-size: var(--font-size-caption);
  opacity: 0.85;
`;

const Description = styled.p`
  margin-block-start: var(--space-sm);
  font-size: var(--font-size-body);
  line-height: var(--line-height-body-long);
  opacity: 0.9;
`;

const Summary = styled.div`
  display: flex;
  align-items: center;
  gap: var(--space-xl);
`;

const DayCircle = styled.div`
  display: grid;
  place-items: center;
  inline-size: calc(var(--layout-stat-height) + var(--space-sm));
  block-size: calc(var(--layout-stat-height) + var(--space-sm));
  border: var(--space-xs) solid var(--color-banner-accent);
  border-radius: var(--radius-full);
  font-family: var(--font-family-number);
  font-size: var(--font-size-num-lg);
  font-weight: var(--font-weight-bold);
  line-height: var(--line-height-num-lg);
`;

const Dates = styled.dl`
  display: grid;
  gap: var(--space-md);
  margin: 0;

  dt {
    font-size: var(--font-size-caption);
    opacity: 0.85;
  }

  dd {
    margin: 0;
    font-family: var(--font-family-number);
    font-size: var(--font-size-num-md);
    font-weight: var(--font-weight-semibold);
  }
`;

// 남은 일수를 "D-6", "D-Day", "D+2"로 줄여 쓴다.
function formatDayLabel(daysLeft) {
  if (daysLeft === 0) return "D-Day";
  return daysLeft > 0 ? `D-${daysLeft}` : `D+${Math.abs(daysLeft)}`;
}

// 예정일 없이 제출 기한만 있을 때의 문구. 그날 검진이 잡힌 것으로 오해하지 않게 기한임을 밝힌다.
function getDueTitle(daysLeft) {
  if (daysLeft > 0) return `제출 기한까지 ${daysLeft}일 남았어요.`;
  if (daysLeft === 0) return "오늘이 제출 기한이에요.";
  return `제출 기한이 ${Math.abs(daysLeft)}일 지났어요.`;
}

function getExamTitle(daysLeft) {
  if (daysLeft > 0) return `다음 건강검진이 ${daysLeft}일 남았어요.`;
  if (daysLeft === 0) return "건강검진 예정일이 오늘이에요.";
  return `건강검진 예정일이 ${Math.abs(daysLeft)}일 지났어요.`;
}

/**
 * 다음 검진을 알려 주는 배너(EMP-01 일정 영역).
 * @param {{ assignment: object | null, today?: Date }} props
 *   assignment는 API-EMP-002 항목 한 건. 없으면 예정이 없다는 안내를 보여 준다.
 */
export default function ExamScheduleBanner({ assignment, today }) {
  if (!assignment) {
    return (
      <Banner aria-label="다음 검진 일정">
        <div>
          <h2>진행 중인 검진 일정이 없어요.</h2>
          <Description>
            인사 담당자가 검진 대상으로 지정하면 이곳에 일정이 보여요.
          </Description>
        </div>
      </Banner>
    );
  }

  // 검진일을 신고해 확인을 기다리는 일정은 이미 검진을 받았으므로 남은 날을 세지 않는다.
  const isReported = assignment.attendanceStatus === "PENDING_CONFIRMATION";
  // 예정일을 기준으로 세고, 없으면 제출 기한을 기준으로 센다.
  const examDate = assignment.scheduledOn;
  const targetDate = examDate ?? assignment.dueOn;
  const getTitle = examDate ? getExamTitle : getDueTitle;
  const daysLeft =
    targetDate && !isReported ? getDaysLeft(targetDate, today) : null;
  const typeLabel = EXAM_TYPE_LABELS[assignment.examType] ?? "건강검진";

  return (
    <Banner aria-label="다음 검진 일정">
      <div>
        <Eyebrow>
          {assignment.examYear}년 {typeLabel}
        </Eyebrow>
        <h2>
          {isReported &&
            "검진일을 신고했어요. 인사 담당자가 확인할 예정이에요."}
          {!isReported &&
            (daysLeft === null
              ? "검진 일정을 확인해 주세요."
              : getTitle(daysLeft))}
        </h2>
        <Description>
          검진 후에는 결과지를 올려 주세요. 보건 담당자가 확인하면 결과와
          사후관리 안내를 이곳에서 볼 수 있어요.
        </Description>
      </div>

      <Summary>
        {daysLeft !== null && (
          <DayCircle
            role="img"
            aria-label={`${examDate ? "검진까지" : "제출 기한까지"} ${formatDayLabel(daysLeft)}`}
          >
            {formatDayLabel(daysLeft)}
          </DayCircle>
        )}
        <Dates>
          <div>
            <dt>{isReported ? "신고한 검진일" : "검진 예정일"}</dt>
            <dd>
              {formatDate(isReported ? assignment.reportedExamOn : examDate)}
            </dd>
          </div>
          <div>
            <dt>제출 기한</dt>
            <dd>{formatDate(assignment.dueOn)}</dd>
          </div>
        </Dates>
      </Summary>
    </Banner>
  );
}
