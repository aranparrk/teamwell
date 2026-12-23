import { useState } from "react";
import styled from "styled-components";
import {
  confirmSmsVerification,
  sendSmsVerification,
} from "../../../api/authApi";
import { getErrorCode, getErrorMessage } from "../../../api/errorMessage";
import Alert from "../../../components/feedback/Alert";
import Button from "../../../components/form/Button";
import FormField from "../../../components/form/FormField";
import Input from "../../../components/form/Input";
import SignupForm from "./SignupForm";
import useCountdown from "./useCountdown";

const CODE_LENGTH = 6;

const Hint = styled.p`
  font-size: var(--font-size-caption);
  line-height: var(--line-height-caption);
  color: var(--color-text-muted);
`;

/** 125초 → "2:05" */
function formatSeconds(seconds) {
  return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, "0")}`;
}

/**
 * 가입 2단계: 명부에 등록된 휴대전화로 인증번호를 받아 확인한다(AUTH-03-01, API-AUTH-010·011).
 * @param {{ affiliation: { affiliationToken: string, phoneLast4: string }, onConfirmed: (signupToken: string) => void, onExpired: (message: string) => void }} props
 */
export default function PhoneStep({ affiliation, onConfirmed, onExpired }) {
  const { affiliationToken, phoneLast4 } = affiliation;
  const [verification, setVerification] = useState(null);
  const [code, setCode] = useState("");
  const [sending, setSending] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const [blocked, setBlocked] = useState(false);
  const [codeError, setCodeError] = useState("");
  const [errorMessage, setErrorMessage] = useState("");
  const remaining = useCountdown(verification?.expiresAt ?? null);
  const resendWait = useCountdown(verification?.resendAvailableAt ?? null);

  const expired = verification !== null && remaining === 0;
  // 5번 틀리면 처음 5분이 끝날 때까지 입력과 재발송을 모두 막는다(AUTH-03 예외).
  const locked = blocked && !expired;
  const busy = sending || confirming;

  async function handleSend() {
    setSending(true);
    setErrorMessage("");
    setCodeError("");
    try {
      setVerification(await sendSmsVerification(affiliationToken));
      setCode("");
      setBlocked(false);
    } catch (error) {
      if (getErrorCode(error) === "AUTH_REQUIRED") {
        onExpired(getErrorMessage(error));
        return;
      }
      setErrorMessage(getErrorMessage(error));
    } finally {
      setSending(false);
    }
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (busy || locked || expired || verification === null) {
      return;
    }
    if (code.length !== CODE_LENGTH) {
      setCodeError(`인증번호 ${CODE_LENGTH}자리를 입력해 주세요.`);
      return;
    }
    setConfirming(true);
    setErrorMessage("");
    setCodeError("");
    try {
      const { signupToken } = await confirmSmsVerification({
        affiliationToken,
        verificationToken: verification.verificationToken,
        code,
      });
      onConfirmed(signupToken);
    } catch (error) {
      const errorCode = getErrorCode(error);
      if (errorCode === "VALIDATION_FAILED") {
        setCodeError(getErrorMessage(error));
      } else {
        setBlocked(errorCode === "RATE_LIMITED");
        setErrorMessage(getErrorMessage(error));
      }
      setConfirming(false);
    }
  }

  return (
    <SignupForm onSubmit={handleSubmit} noValidate>
      <p>
        회사에 등록된 휴대전화(끝 번호 <strong>{phoneLast4}</strong>)로
        인증번호를 보내요.
      </p>
      {verification === null ? (
        <Button onClick={handleSend} loading={sending} fullWidth>
          인증번호 받기
        </Button>
      ) : (
        <>
          <FormField
            id="signup-code"
            label="인증번호"
            helperText={
              expired ? undefined : `남은 시간 ${formatSeconds(remaining)}`
            }
            error={expired ? "인증 시간이 만료되었습니다." : codeError}
          >
            <Input
              inputMode="numeric"
              autoComplete="one-time-code"
              maxLength={CODE_LENGTH}
              value={code}
              onChange={(event) =>
                setCode(event.target.value.replace(/\D/g, ""))
              }
              disabled={locked || expired}
              required
            />
          </FormField>
          <Button
            type="submit"
            loading={confirming}
            disabled={sending || locked || expired}
            fullWidth
          >
            인증번호 확인
          </Button>
          <Button
            variant="secondary"
            onClick={handleSend}
            loading={sending}
            disabled={confirming || locked || resendWait > 0}
            fullWidth
          >
            {resendWait > 0 && !locked
              ? `인증번호 다시 받기 (${resendWait}초 뒤)`
              : "인증번호 다시 받기"}
          </Button>
        </>
      )}
      {errorMessage && !(blocked && expired) && (
        <Alert tone="error">
          {errorMessage}
          {locked && ` (남은 시간 ${formatSeconds(remaining)})`}
        </Alert>
      )}
      <Hint>
        휴대전화 번호가 바뀌었나요? 인사 담당자에게 등록 번호 수정을 요청해
        주세요.
      </Hint>
      <Button variant="ghost" onClick={() => onExpired("")} disabled={busy}>
        기업코드·사번 다시 입력
      </Button>
    </SignupForm>
  );
}
