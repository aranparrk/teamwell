import { useState } from "react";
import styled from "styled-components";
import { getErrorMessage } from "../../../api/errorMessage";
import {
  createConsultation,
  updateConsultation,
} from "../../../api/followUpConsultationApi";
import Alert from "../../../components/feedback/Alert";
import ConfirmDialog from "../../../components/feedback/ConfirmDialog";
import Button from "../../../components/form/Button";
import FormField from "../../../components/form/FormField";
import Input from "../../../components/form/Input";
import Textarea from "../../../components/form/Textarea";
import { Muted, Row, SectionTitle, Stack } from "../../components/ui";

const LOCATION_MAX_LENGTH = 200;
const MEMO_MAX_LENGTH = 500;

const List = styled.ul`
  display: grid;
  gap: var(--space-md);
  margin: 0;
  padding: 0;
  list-style: none;
`;

const KOREA_TIME = new Intl.DateTimeFormat("en-CA", {
  timeZone: "Asia/Seoul",
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
  hour: "2-digit",
  minute: "2-digit",
  hourCycle: "h23",
});

// 상담 일시는 보는 사람의 컴퓨터 설정과 상관없이 한국 시간으로 보여 준다.
function formatKoreaTime(value) {
  const parts = Object.fromEntries(
    KOREA_TIME.formatToParts(new Date(value)).map((part) => [
      part.type,
      part.value,
    ]),
  );
  return `${parts.year}.${parts.month}.${parts.day} ${parts.hour}:${parts.minute}`;
}

function RegisterForm({ caseId, onRegistered, onCancel }) {
  const [time, setTime] = useState("");
  const [location, setLocation] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const submit = async (event) => {
    event.preventDefault();
    if (!time) {
      setError("상담 날짜와 시간을 입력해 주세요.");
      return;
    }
    // 입력칸의 값에는 시간대가 없으므로 한국 시간(+09:00)으로 읽는다.
    const scheduledAt = new Date(`${time}:00+09:00`);
    if (scheduledAt.getTime() <= Date.now()) {
      setError("지난 시각에는 상담을 등록할 수 없어요.");
      return;
    }
    if (!location.trim()) {
      setError("상담 장소를 입력해 주세요.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      onRegistered(
        await createConsultation(caseId, {
          scheduledAt: scheduledAt.toISOString(),
          location: location.trim(),
        }),
      );
    } catch (requestError) {
      setError(getErrorMessage(requestError));
      setBusy(false);
    }
  };

  return (
    <form onSubmit={submit} noValidate>
      <Stack $gap="sm">
        <FormField label="상담 날짜·시간 (한국 시간)" required>
          <Input
            type="datetime-local"
            value={time}
            disabled={busy}
            onChange={(event) => setTime(event.target.value)}
          />
        </FormField>
        <FormField label="장소" required>
          <Input
            value={location}
            maxLength={LOCATION_MAX_LENGTH}
            disabled={busy}
            onChange={(event) => setLocation(event.target.value)}
          />
        </FormField>
        {error && <Alert tone="error">{error}</Alert>}
        <Row>
          <Button type="submit" disabled={busy}>
            등록하기
          </Button>
          <Button variant="outline" disabled={busy} onClick={onCancel}>
            닫기
          </Button>
        </Row>
      </Stack>
    </form>
  );
}

/** 예정 상담 한 건의 "상담 완료"(메모 필수)와 "상담 취소"(확인 후). */
function ConsultationActions({ consultationId, onChanged }) {
  const [completing, setCompleting] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const [memo, setMemo] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const send = async (body) => {
    setBusy(true);
    setError("");
    try {
      onChanged(await updateConsultation(consultationId, body));
    } catch (requestError) {
      setError(getErrorMessage(requestError));
      setBusy(false);
    }
  };

  const complete = () => {
    if (!memo.trim()) {
      setError("상담 메모를 입력해 주세요.");
      return;
    }
    send({ status: "COMPLETED", memo: memo.trim() });
  };

  return (
    <Stack $gap="sm">
      {completing && (
        <FormField
          label="상담 메모"
          required
          helperText={`${memo.length} / ${MEMO_MAX_LENGTH}자`}
        >
          <Textarea
            value={memo}
            maxLength={MEMO_MAX_LENGTH}
            disabled={busy}
            onChange={(event) => setMemo(event.target.value)}
          />
        </FormField>
      )}
      {error && <Alert tone="error">{error}</Alert>}
      <Row>
        {completing ? (
          <Button disabled={busy} onClick={complete}>
            완료 저장
          </Button>
        ) : (
          <Button disabled={busy} onClick={() => setCompleting(true)}>
            상담 완료
          </Button>
        )}
        <Button
          variant="outline"
          disabled={busy}
          onClick={() => setConfirming(true)}
        >
          상담 취소
        </Button>
      </Row>
      {confirming && (
        <ConfirmDialog
          open
          title="상담을 취소할까요?"
          cancelLabel="돌아가기"
          confirmLabel="취소하기"
          onCancel={() => setConfirming(false)}
          onConfirm={() => {
            setConfirming(false);
            send({ status: "CANCELED" });
          }}
        >
          취소하면 되돌릴 수 없어요. 일정을 바꾸려면 취소한 뒤 새로 등록해
          주세요.
        </ConfirmDialog>
      )}
    </Stack>
  );
}

/**
 * 사후관리 상세 창의 상담 일정(API-HEALTH-020, 021).
 * 상세를 다시 부르면 열람 기록이 또 남기 때문에, 처리한 결과는 서버 응답으로 여기서 바로 반영한다.
 */
export default function ConsultationSection({
  caseId,
  status,
  ownRecord,
  initialConsultations,
}) {
  const [consultations, setConsultations] = useState(initialConsultations);
  const [registering, setRegistering] = useState(false);
  const [deliveryFailed, setDeliveryFailed] = useState(false);

  const register = (created) => {
    setConsultations((current) =>
      [
        ...current,
        { ...created, completedAt: null, canceledAt: null, memo: null },
      ].sort((a, b) => new Date(a.scheduledAt) - new Date(b.scheduledAt)),
    );
    setDeliveryFailed(created.deliveryStatus === "FAILED");
    setRegistering(false);
  };

  const change = (consultationId) => (result) => {
    setConsultations((current) =>
      current.map((consultation) =>
        consultation.consultationId === consultationId
          ? {
              ...consultation,
              completedAt: result.completedAt,
              canceledAt: result.canceledAt,
              memo: result.memo,
            }
          : consultation,
      ),
    );
  };

  return (
    <Stack $gap="sm">
      <SectionTitle>상담 일정</SectionTitle>
      {deliveryFailed && (
        <Alert tone="warning">
          상담은 등록했지만 직원에게 알림을 보내지 못했어요.
        </Alert>
      )}
      {consultations.length === 0 ? (
        <Muted>등록된 상담이 없어요.</Muted>
      ) : (
        <List>
          {consultations.map((consultation) => (
            <li key={consultation.consultationId}>
              <strong>{formatKoreaTime(consultation.scheduledAt)}</strong>
              <Muted>{consultation.location}</Muted>
              {consultation.completedAt && (
                <Muted>
                  상담 완료 {formatKoreaTime(consultation.completedAt)}
                  {consultation.memo ? ` · 메모: ${consultation.memo}` : ""}
                </Muted>
              )}
              {consultation.canceledAt && <Muted>취소됨</Muted>}
              {!ownRecord &&
                !consultation.completedAt &&
                !consultation.canceledAt && (
                  <ConsultationActions
                    consultationId={consultation.consultationId}
                    onChanged={change(consultation.consultationId)}
                  />
                )}
            </li>
          ))}
        </List>
      )}
      {status === "IN_PROGRESS" &&
        !ownRecord &&
        (registering ? (
          <RegisterForm
            caseId={caseId}
            onRegistered={register}
            onCancel={() => setRegistering(false)}
          />
        ) : (
          <Row>
            <Button onClick={() => setRegistering(true)}>상담 등록</Button>
          </Row>
        ))}
    </Stack>
  );
}
