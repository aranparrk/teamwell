import { useState } from "react";
import Alert from "../../../components/feedback/Alert";
import Button from "../../../components/form/Button";
import { getErrorMessage } from "../../../api/errorMessage";
import { sendExamReminder } from "../../../api/examReminderApi";
import { Row, Stack } from "../../components/ui";

// 서버와 같이 한국 날짜로 비교한다. en-CA는 YYYY-MM-DD 모양이라 dueOn과 문자열로 비교할 수 있다.
const todayInSeoul = () =>
  new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Seoul" }).format(
    new Date(),
  );

/**
 * 추가검진 한 줄의 "다시 알리기"(API-HEALTH-019). 관리 중이고, 제출 기한이 지났고,
 * 결과지를 내지 않았거나 반려된 경우에만 보인다. 최종 확인은 서버가 한다.
 * @param {{ caseStatus: string, exam: { assignmentId: number, dueOn: string|null, reviewStatus: string|null } }} props
 */
export default function AdditionalExamReminder({ caseStatus, exam }) {
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState(null);

  const notSubmitted = !exam.reviewStatus || exam.reviewStatus === "REJECTED";
  const overdue = exam.dueOn != null && exam.dueOn < todayInSeoul();
  if (caseStatus !== "IN_PROGRESS" || !notSubmitted || !overdue) return null;

  const send = async () => {
    setBusy(true);
    setResult(null);
    try {
      const { deliveryStatus } = await sendExamReminder(exam.assignmentId);
      setResult(
        deliveryStatus === "SENT"
          ? { tone: "success", message: "다시 알렸어요." }
          : {
              tone: "error",
              message: "알림을 만들었지만 보내지 못했어요.",
            },
      );
    } catch (requestError) {
      setResult({ tone: "error", message: getErrorMessage(requestError) });
    }
    setBusy(false);
  };

  return (
    <Stack $gap="sm">
      <Row>
        <Button variant="secondary" disabled={busy} onClick={send}>
          다시 알리기
        </Button>
      </Row>
      {result && <Alert tone={result.tone}>{result.message}</Alert>}
    </Stack>
  );
}
