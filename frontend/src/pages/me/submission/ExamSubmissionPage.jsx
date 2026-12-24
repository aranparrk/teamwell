import { useState } from "react";
import { useNavigate, useParams } from "react-router";
import styled from "styled-components";
import { getErrorMessage } from "../../../api/errorMessage";
import { submitExamResult } from "../../../api/myExamSubmissionApi";
import Card from "../../../components/display/Card";
import StatusBadge from "../../../components/display/StatusBadge";
import Alert from "../../../components/feedback/Alert";
import ErrorState from "../../../components/feedback/ErrorState";
import Skeleton from "../../../components/feedback/Skeleton";
import Button from "../../../components/form/Button";
import DatePicker from "../../../components/form/DatePicker";
import FileUpload from "../../../components/form/FileUpload";
import FormField from "../../../components/form/FormField";
import PageHeader from "../../../components/layout/PageHeader";
import { usePageBreadcrumbs } from "../../../routes/usePageBreadcrumbs";
import {
  ATTENDANCE_STATUS_VIEW,
  EXAM_TYPE_LABELS,
  formatDate,
} from "../examScheduleUtils";
import ConsentModal from "./ConsentModal";
import { CONSENT_POLICY } from "./consentPolicy";
import { formatFileSize, getFileError } from "./submissionFile";
import useExamAssignment from "./useExamAssignment";

const Sections = styled.div`
  display: grid;
  gap: var(--space-xl);
  max-inline-size: 760px;
`;

const Summary = styled.dl`
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(140px, 1fr));
  gap: var(--space-lg);
  margin: 0;

  dt {
    margin-block-end: var(--space-xs);
    color: var(--color-text-muted);
    font-size: var(--font-size-caption);
  }

  dd {
    margin: 0;
    font-weight: var(--font-weight-semibold);
  }
`;

const Form = styled.form`
  display: grid;
  gap: var(--space-xl);
`;

const Actions = styled.div`
  display: flex;
  justify-content: flex-end;
  gap: var(--space-sm);
  margin-block-start: var(--space-xl);
`;

function AssignmentSummary({ assignment }) {
  const attendance = ATTENDANCE_STATUS_VIEW[assignment.attendanceStatus];
  return (
    <Card title="제출할 검진">
      <Summary>
        <div>
          <dt>검진</dt>
          <dd>
            {assignment.examYear}년{" "}
            {EXAM_TYPE_LABELS[assignment.examType] ?? assignment.examType}{" "}
            {assignment.roundNo}차
          </dd>
        </div>
        <div>
          <dt>제출 기한</dt>
          <dd>{formatDate(assignment.dueOn)}</dd>
        </div>
        <div>
          <dt>수검 상태</dt>
          <dd>
            <StatusBadge tone={attendance?.tone ?? "neutral"}>
              {attendance?.label ?? assignment.attendanceStatus}
            </StatusBadge>
          </dd>
        </div>
      </Summary>
    </Card>
  );
}

function SubmissionForm({ assignment, onSubmitted, onCancel }) {
  const [file, setFile] = useState(null);
  const [fileError, setFileError] = useState(null);
  const [examinedOn, setExaminedOn] = useState(assignment.reportedExamOn ?? "");
  const [consentOpen, setConsentOpen] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState(null);

  const handleAgree = async () => {
    setSubmitting(true);
    setSubmitError(null);
    try {
      const submission = await submitExamResult(assignment.assignmentId, {
        file,
        examinedOn,
        consentPolicyVersion: CONSENT_POLICY.version,
      });
      onSubmitted(submission);
    } catch (error) {
      setSubmitError(getErrorMessage(error));
      setSubmitting(false);
    }
  };

  return (
    <Card title="결과지 올리기">
      <Form
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          const error = getFileError(file);
          setFileError(error);
          if (!error) {
            setSubmitError(null);
            setConsentOpen(true);
          }
        }}
      >
        <FormField
          label="검진 결과지"
          required
          error={fileError}
          helperText={
            file
              ? `선택한 파일 크기 ${formatFileSize(file.size)}`
              : "PDF 파일 1개, 10MB 이하"
          }
        >
          <FileUpload
            accept="application/pdf"
            onChange={(event) => {
              const selected = event.target.files[0] ?? null;
              setFile(selected);
              setFileError(selected ? getFileError(selected) : null);
            }}
          />
        </FormField>
        <FormField
          label="검진일 (선택)"
          helperText="결과지에 적힌 검진 날짜예요. 모르면 비워 두세요."
        >
          <DatePicker
            value={examinedOn}
            onChange={(event) => setExaminedOn(event.target.value)}
          />
        </FormField>
        <Actions>
          <Button variant="secondary" onClick={onCancel}>
            취소
          </Button>
          <Button type="submit">제출하기</Button>
        </Actions>
      </Form>
      {consentOpen && (
        <ConsentModal
          submitting={submitting}
          errorMessage={submitError}
          onClose={() => setConsentOpen(false)}
          onAgree={handleAgree}
        />
      )}
    </Card>
  );
}

/** 결과지 제출(EMP-02, /me/exams/:assignmentId/submit). 첫 제출과 재제출이 같은 화면을 쓴다. */
export default function ExamSubmissionPage() {
  const title = "결과지 제출";
  const breadcrumbs = usePageBreadcrumbs(title);
  const navigate = useNavigate();
  const { assignmentId } = useParams();
  const { status, assignment, errorMessage, reload } =
    useExamAssignment(assignmentId);
  const [submission, setSubmission] = useState(null);

  const goHome = () => navigate("/me");

  return (
    <>
      <PageHeader title={title} breadcrumbs={breadcrumbs} />
      <Sections>
        {status === "loading" && (
          <Skeleton height="var(--layout-chart-height)" />
        )}
        {status === "error" && (
          <Card>
            <ErrorState
              title="검진 일정을 불러오지 못했어요."
              description={errorMessage}
              onRetry={reload}
            />
          </Card>
        )}
        {status === "success" && (
          <>
            <AssignmentSummary assignment={assignment} />
            {submission ? (
              <Card title="제출 완료">
                <Alert tone="success">
                  결과지를 접수했어요. 내용을 읽은 뒤 보건 담당자가 확인해요.
                </Alert>
                <Actions>
                  <Button onClick={goHome}>나의 건강 홈으로</Button>
                </Actions>
              </Card>
            ) : (
              <SubmissionForm
                assignment={assignment}
                onSubmitted={setSubmission}
                onCancel={goHome}
              />
            )}
          </>
        )}
      </Sections>
    </>
  );
}
