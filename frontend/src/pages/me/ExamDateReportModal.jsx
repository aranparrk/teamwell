import { useId, useState } from "react";
import styled from "styled-components";
import {
  getErrorCode,
  getErrorMessage,
  getFieldErrors,
} from "../../api/errorMessage";
import { reportExamDate } from "../../api/examAssignmentApi";
import Alert from "../../components/feedback/Alert";
import Modal from "../../components/feedback/Modal";
import Button from "../../components/form/Button";
import DatePicker from "../../components/form/DatePicker";
import FormField from "../../components/form/FormField";
import {
  EXAM_TYPE_LABELS,
  getExamDateError,
  getTodayString,
} from "./examScheduleUtils";

const Form = styled.form`
  display: grid;
  gap: var(--space-lg);
`;

// 그사이 일정이 확정되었거나 없어진 경우. 다시 보내도 성공할 수 없어 목록을 새로 불러와야 한다.
const UNAVAILABLE_CODES = ["INVALID_STATE", "RESOURCE_NOT_FOUND"];

/**
 * 검진일 신고 창(EMP-01-05). 확인 대기 중인 일정이면 신고한 날짜를 고친다.
 * 열 때마다 새로 그려야(조건부 렌더링) 이전에 입력한 날짜가 남지 않는다.
 * @param {{
 *   assignment: object,
 *   onClose: () => void,
 *   onReported: () => void,
 *   onUnavailable: (message: string) => void,
 * }} props onUnavailable은 더는 신고할 수 없는 일정(404, 409)일 때 서버 문구와 함께 부른다.
 */
export default function ExamDateReportModal({
  assignment,
  onClose,
  onReported,
  onUnavailable,
}) {
  const formId = useId();
  const isPending = assignment.attendanceStatus === "PENDING_CONFIRMATION";
  const [examinedOn, setExaminedOn] = useState(
    isPending ? assignment.reportedExamOn : "",
  );
  const [dateError, setDateError] = useState(null);
  const [submitError, setSubmitError] = useState(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (event) => {
    event.preventDefault();
    const error = getExamDateError(examinedOn);
    setDateError(error);
    setSubmitError(null);
    if (error || submitting) return;

    setSubmitting(true);
    try {
      await reportExamDate(assignment.assignmentId, examinedOn);
    } catch (requestError) {
      if (UNAVAILABLE_CODES.includes(getErrorCode(requestError))) {
        onUnavailable(getErrorMessage(requestError));
        return;
      }
      const fieldError = getFieldErrors(requestError).examinedOn ?? null;
      setDateError(fieldError);
      setSubmitError(fieldError ? null : getErrorMessage(requestError));
      setSubmitting(false);
      return;
    }
    onReported();
  };

  return (
    <Modal
      open
      title={isPending ? "검진일 수정" : "검진일 신고"}
      description={`${assignment.examYear}년 ${EXAM_TYPE_LABELS[assignment.examType] ?? assignment.examType} ${assignment.roundNo}차`}
      closeLabel="취소"
      onClose={() => {
        // 보내는 중에 닫으면 신고됐는지 알 수 없게 되므로 막는다.
        if (!submitting) onClose();
      }}
      actions={
        <Button type="submit" form={formId} loading={submitting}>
          {isPending ? "수정하기" : "신고하기"}
        </Button>
      }
    >
      <Form id={formId} noValidate onSubmit={handleSubmit}>
        <FormField
          label="검진받은 날짜"
          required
          error={dateError}
          helperText="신고하면 인사 담당자가 확인한 뒤 수검 완료로 바뀌어요."
        >
          <DatePicker
            value={examinedOn}
            max={getTodayString()}
            disabled={submitting}
            onChange={(event) => {
              setExaminedOn(event.target.value);
              setDateError(null);
            }}
          />
        </FormField>
        {submitError && <Alert tone="error">{submitError}</Alert>}
      </Form>
    </Modal>
  );
}
