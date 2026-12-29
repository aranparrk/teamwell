import { useRef, useState } from "react";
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
import Radio from "../../../components/form/Radio";
import PageHeader from "../../../components/layout/PageHeader";
import { usePageBreadcrumbs } from "../../../routes/usePageBreadcrumbs";
import {
  ATTENDANCE_STATUS_VIEW,
  EXAM_TYPE_LABELS,
  formatDate,
} from "../examScheduleUtils";
import ConsentModal from "./ConsentModal";
import { CONSENT_POLICY } from "./consentPolicy";
import PhotoList from "./PhotoList";
import { formatFileSize, getFileError, getPhotoError } from "./submissionFile";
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

const MethodGroup = styled.fieldset`
  display: flex;
  gap: var(--space-xl);
  margin: 0;
  padding: 0;
  border: 0;

  legend {
    margin-block-end: var(--space-sm);
    padding: 0;
    font-weight: var(--font-weight-semibold);
  }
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

// 파일 입력칸은 고른 파일을 비우면 "선택된 파일 없음"이 보여서, 숨기고 버튼으로 연다.
function PhotoPicker(props) {
  const inputRef = useRef(null);
  return (
    <div>
      <FileUpload {...props} ref={inputRef} hidden />
      <Button
        variant="secondary"
        aria-describedby={props["aria-describedby"]}
        onClick={() => inputRef.current.click()}
      >
        사진 추가
      </Button>
    </div>
  );
}

function SubmissionForm({ assignment, onSubmitted, onCancel }) {
  const [method, setMethod] = useState("pdf");
  const [file, setFile] = useState(null);
  // 같은 파일을 두 번 골라도 목록에서 구분되게 사진마다 번호를 붙인다.
  const [photoItems, setPhotoItems] = useState([]);
  const nextPhotoId = useRef(0);
  const [fileError, setFileError] = useState(null);
  const [examinedOn, setExaminedOn] = useState(assignment.reportedExamOn ?? "");
  const [consentOpen, setConsentOpen] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState(null);

  const isPhoto = assignment.photoSubmissionEnabled && method === "photo";
  const photos = photoItems.map((item) => item.file);

  const changeMethod = (nextMethod) => {
    setMethod(nextMethod);
    // PDF 입력칸은 다시 그리면 비므로 고른 파일도 함께 비운다. 사진 목록은 남긴다.
    setFile(null);
    setFileError(null);
    setSubmitError(null);
  };

  const changePhotos = (nextItems) => {
    setPhotoItems(nextItems);
    setFileError(
      nextItems.length > 0
        ? getPhotoError(nextItems.map((item) => item.file))
        : null,
    );
  };

  const handleAgree = async () => {
    setSubmitting(true);
    setSubmitError(null);
    try {
      const submission = await submitExamResult(assignment.assignmentId, {
        ...(isPhoto ? { photos } : { file }),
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
          const error = isPhoto ? getPhotoError(photos) : getFileError(file);
          setFileError(error);
          if (!error) {
            setSubmitError(null);
            setConsentOpen(true);
          }
        }}
      >
        {assignment.photoSubmissionEnabled && (
          <MethodGroup>
            <legend>제출 방식</legend>
            <Radio
              name="submissionMethod"
              label="PDF 파일"
              checked={!isPhoto}
              onChange={() => changeMethod("pdf")}
            />
            <Radio
              name="submissionMethod"
              label="사진"
              checked={isPhoto}
              onChange={() => changeMethod("photo")}
            />
          </MethodGroup>
        )}
        {isPhoto ? (
          <>
            <FormField
              key="photo"
              label="검진 결과지"
              required
              error={fileError}
              helperText="JPG·PNG 최대 10장, 한 장 10MB, 합계 50MB 이하. 목록 순서대로 한 파일로 합쳐요."
            >
              <PhotoPicker
                accept="image/jpeg,image/png"
                multiple
                onChange={(event) => {
                  const added = Array.from(event.target.files, (photo) => ({
                    id: nextPhotoId.current++,
                    file: photo,
                  }));
                  // 뺀 사진을 다시 고를 수 있게 입력값을 비운다.
                  event.target.value = "";
                  changePhotos([...photoItems, ...added]);
                }}
              />
            </FormField>
            {photoItems.length > 0 && (
              <PhotoList items={photoItems} onChange={changePhotos} />
            )}
          </>
        ) : (
          <FormField
            key="pdf"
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
        )}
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
          submittingMessage={
            isPhoto
              ? "사진을 한 파일로 합치고 있어요. 잠시만 기다려 주세요."
              : undefined
          }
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
                  <Button variant="secondary" onClick={goHome}>
                    나의 건강 홈으로
                  </Button>
                  <Button
                    onClick={() =>
                      navigate(`/me/exams/${assignmentId}/submissions`)
                    }
                  >
                    제출 현황 보기
                  </Button>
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
