import { useState } from "react";
import Alert from "../../../components/feedback/Alert";
import Button from "../../../components/form/Button";
import Checkbox from "../../../components/form/Checkbox";
import DatePicker from "../../../components/form/DatePicker";
import FormField from "../../../components/form/FormField";
import Select from "../../../components/form/Select";
import Textarea from "../../../components/form/Textarea";
import { getErrorMessage } from "../../../api/errorMessage";
import { reviewExamSubmission } from "../../../api/examSubmissionApi";
import { Muted, Row, SectionTitle, Stack } from "../../components/ui";
import { JUDGMENTS } from "../../rules";
import { REASON_MAX_LENGTH, REJECTION_REASONS } from "./examResultLabels";

// 지금 상태에서 할 수 있는 처리와, 못 할 때 보여 줄 안내를 정한다.
// 서버도 같은 규칙으로 다시 확인하므로 화면은 버튼을 켜고 끄는 데만 쓴다.
function getAvailability(detail) {
  const { latest, reviewStatus, selfHandlingBlocked, followUpCaseId } = detail;
  if (selfHandlingBlocked) {
    return {
      hint: "다른 보건 담당자가 있어 본인의 결과지는 직접 처리할 수 없어요.",
    };
  }
  if (!latest) {
    return { hint: "다시 제출되기 전의 결과지라 처리할 수 없어요." };
  }
  if (reviewStatus === "PENDING_REVIEW") {
    return { canReview: true };
  }
  if (reviewStatus === "APPROVED") {
    return followUpCaseId == null
      ? { canRevoke: true }
      : {
          hint: "사후관리 대상으로 지정된 뒤에는 승인을 취소할 수 없어요.",
        };
  }
  if (reviewStatus === "REJECTED") {
    return {
      hint: "반려한 결과지예요. 직원이 다시 제출하면 새 결과지로 확인해 주세요.",
    };
  }
  return { hint: "결과지 글자를 읽은 뒤에 처리할 수 있어요." };
}

/**
 * 결과지 승인·반려·승인 취소 버튼과 입력 칸.
 * 서버 답이 오기 전에는 모든 버튼을 막아 두 번 눌리지 않게 한다.
 * 기계가 검진일이나 판정을 못 읽었으면 원본을 보고 직접 입력한 뒤 승인한다.
 * 읽은 값이 틀렸으면 "읽은 값 고치기"로 고치며, 바꾼 값만 보낸다.
 * @param {{ detail: object, onReviewed: (message: string) => void }} props
 */
export default function ReviewActions({ detail, onReviewed }) {
  const {
    canReview = false,
    canRevoke = false,
    hint,
  } = getAvailability(detail);
  const [form, setForm] = useState(null); // null | "REJECTED" | "APPROVAL_REVOKED"
  const [reason, setReason] = useState("");
  const [examinedOn, setExaminedOn] = useState("");
  const [judgments, setJudgments] = useState([]);
  const [editing, setEditing] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const needsDate = detail.examinedOn == null;
  const needsJudgments = detail.judgments.length === 0;
  const hasReadValues = !needsDate || !needsJudgments;
  const showDate = needsDate || editing;
  const showJudgments = needsJudgments || editing;

  const startEditing = () => {
    if (!needsDate) setExaminedOn(detail.examinedOn);
    if (!needsJudgments) setJudgments(detail.judgments);
    setEditing(true);
    setError("");
  };

  // 고치던 값은 보내지 않고, 다시 열면 읽은 값으로 새로 채워져요.
  const cancelEditing = () => {
    setEditing(false);
    setError("");
  };

  const submit = async (review, doneMessage) => {
    setBusy(true);
    setError("");
    try {
      await reviewExamSubmission(detail.submissionId, review);
      onReviewed(doneMessage);
    } catch (requestError) {
      setError(getErrorMessage(requestError));
    } finally {
      setBusy(false);
    }
  };

  const approve = () => {
    if (showDate && !examinedOn) {
      setError(
        needsDate
          ? "검진일을 읽지 못했어요. 원본을 보고 입력하거나 반려해 주세요."
          : "검진일을 비운 채로는 승인할 수 없어요.",
      );
      return;
    }
    if (showJudgments && judgments.length === 0) {
      setError(
        needsJudgments
          ? "판정을 읽지 못했어요. 원본을 보고 고르거나 반려해 주세요."
          : "판정을 모두 지운 채로는 승인할 수 없어요.",
      );
      return;
    }
    const review = { action: "APPROVED" };
    if (showDate && examinedOn !== detail.examinedOn) {
      review.examinedOn = examinedOn;
    }
    // 판정은 순서가 달라도 내용이 같으면 바꾸지 않은 거예요.
    const judgmentsChanged =
      judgments.length !== detail.judgments.length ||
      judgments.some((code) => !detail.judgments.includes(code));
    if (showJudgments && judgmentsChanged) review.judgments = judgments;
    submit(review, "승인했어요. 직원에게 알림은 가지 않아요.");
  };

  const sendReason = () => {
    const trimmed = reason.trim();
    if (!trimmed) {
      setError("사유를 입력해 주세요.");
      return;
    }
    submit(
      { action: form, reason: trimmed },
      form === "REJECTED"
        ? "반려했어요. 직원에게 반려 알림을 보냈어요."
        : "승인을 취소했어요. 다시 확인 대기 상태예요.",
    );
  };

  const openForm = (action) => {
    setForm(action);
    setReason("");
    setError("");
  };

  const toggleJudgment = (code) =>
    setJudgments((current) =>
      current.includes(code)
        ? current.filter((item) => item !== code)
        : [...current, code],
    );

  return (
    <Stack $gap="sm">
      <SectionTitle>결과지 처리</SectionTitle>
      {hint && <Muted>{hint}</Muted>}

      {canReview && hasReadValues && (
        <Row>
          {editing ? (
            <Button variant="ghost" disabled={busy} onClick={cancelEditing}>
              취소
            </Button>
          ) : (
            <Button variant="secondary" disabled={busy} onClick={startEditing}>
              읽은 값 고치기
            </Button>
          )}
        </Row>
      )}

      {canReview && (showDate || showJudgments) && (
        <Stack $gap="sm">
          {(needsDate || needsJudgments) && (
            <Alert tone="warning">
              기계가 읽지 못한 값이 있어요. 원본 PDF를 보고 직접 입력한 뒤
              승인할 수 있어요.
            </Alert>
          )}
          {showDate && (
            <FormField label="검진일 (직접 입력)" required>
              <DatePicker
                value={examinedOn}
                disabled={busy}
                onChange={(event) => setExaminedOn(event.target.value)}
              />
            </FormField>
          )}
          {showJudgments && (
            <fieldset>
              <legend>판정 (직접 입력, 여러 개 선택 가능)</legend>
              <Stack $gap="sm">
                {Object.entries(JUDGMENTS).map(([code, { label }]) => (
                  <Checkbox
                    key={code}
                    label={label}
                    checked={judgments.includes(code)}
                    disabled={busy}
                    onChange={() => toggleJudgment(code)}
                  />
                ))}
              </Stack>
            </fieldset>
          )}
        </Stack>
      )}

      <Row>
        <Button disabled={!canReview || busy} onClick={approve}>
          승인
        </Button>
        <Button
          variant="danger"
          disabled={!canReview || busy}
          onClick={() => openForm("REJECTED")}
        >
          반려
        </Button>
        <Button
          variant="secondary"
          disabled={!canRevoke || busy}
          onClick={() => openForm("APPROVAL_REVOKED")}
        >
          승인 취소
        </Button>
      </Row>

      {form && (
        <Stack $gap="sm">
          {form === "REJECTED" && (
            <Select
              aria-label="자주 쓰는 반려 사유"
              value=""
              disabled={busy}
              onChange={(event) => {
                const preset = REJECTION_REASONS.find(
                  ({ value }) => value === event.target.value,
                );
                if (preset) setReason(preset.text);
              }}
              options={[
                { value: "", label: "자주 쓰는 사유에서 고르기" },
                ...REJECTION_REASONS.map(({ value, label }) => ({
                  value,
                  label,
                })),
              ]}
            />
          )}
          <FormField
            label={form === "REJECTED" ? "반려 사유" : "승인 취소 사유"}
            required
            helperText={`${reason.length} / ${REASON_MAX_LENGTH}자${
              form === "REJECTED" ? " · 이 사유가 직원에게 알림으로 가요." : ""
            }`}
          >
            <Textarea
              value={reason}
              maxLength={REASON_MAX_LENGTH}
              disabled={busy}
              onChange={(event) => setReason(event.target.value)}
            />
          </FormField>
          <Row>
            <Button
              variant={form === "REJECTED" ? "danger" : "primary"}
              disabled={busy}
              onClick={sendReason}
            >
              {form === "REJECTED" ? "반려하기" : "승인 취소하기"}
            </Button>
            <Button
              variant="ghost"
              disabled={busy}
              onClick={() => setForm(null)}
            >
              닫기
            </Button>
          </Row>
        </Stack>
      )}

      {error && <Alert tone="error">{error}</Alert>}
    </Stack>
  );
}
