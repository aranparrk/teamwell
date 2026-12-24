import { useState } from "react";
import styled from "styled-components";
import {
  completePasswordReset,
  resendPasswordResetCode,
} from "../../../api/authApi";
import {
  getErrorCode,
  getErrorMessage,
  getFieldErrors,
} from "../../../api/errorMessage";
import Alert from "../../../components/feedback/Alert";
import Button from "../../../components/form/Button";
import FormField from "../../../components/form/FormField";
import Input from "../../../components/form/Input";
import PasswordInput from "../../../components/form/PasswordInput";
import SignupForm from "../signup/SignupForm";
import formatSeconds from "../signup/formatSeconds";
import useCountdown from "../signup/useCountdown";

const CODE_LENGTH = 6;
const PASSWORD_MIN_LENGTH = 15;
const PASSWORD_MISMATCH_MESSAGE = "비밀번호가 일치하지 않습니다.";

const Hint = styled.p`
  font-size: var(--font-size-caption);
  line-height: var(--line-height-caption);
  color: var(--color-text-muted);
`;

/**
 * 재설정 2단계: 인증번호와 새 비밀번호를 한 번에 보낸다(API-AUTH-018·019).
 * @param {{ email: string, reset: { resetToken: string, expiresAt: string, resendAvailableAt: string, message: string }, onCompleted: () => void, onRestart: () => void }} props
 */
export default function NewPasswordStep({
  email,
  reset,
  onCompleted,
  onRestart,
}) {
  const [message, setMessage] = useState(reset.message);
  const [resendAvailableAt, setResendAvailableAt] = useState(
    reset.resendAvailableAt,
  );
  const [code, setCode] = useState("");
  const [password, setPassword] = useState("");
  const [passwordConfirmation, setPasswordConfirmation] = useState("");
  const [confirmationTouched, setConfirmationTouched] = useState(false);
  const [resending, setResending] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [blocked, setBlocked] = useState(false);
  const [errorMessage, setErrorMessage] = useState("");
  const [fieldErrors, setFieldErrors] = useState({});
  // 다시 받아도 입력 마감은 처음 시각 그대로다.
  const remaining = useCountdown(reset.expiresAt);
  const resendWait = useCountdown(resendAvailableAt);

  const expired = remaining === 0;
  // 만료되거나 5번 틀리면 이 증표로는 더 할 수 없어 처음부터 다시 해야 한다.
  const closed = expired || blocked;
  const mismatched = password !== passwordConfirmation;

  async function handleResend() {
    setResending(true);
    setErrorMessage("");
    setFieldErrors({});
    try {
      const resent = await resendPasswordResetCode(reset.resetToken);
      setMessage(resent.message);
      setResendAvailableAt(resent.resendAvailableAt);
      setCode("");
    } catch (error) {
      setErrorMessage(getErrorMessage(error));
    } finally {
      setResending(false);
    }
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (submitting || resending || closed) {
      return;
    }
    setErrorMessage("");
    const inputErrors = {};
    if (code.length !== CODE_LENGTH) {
      inputErrors.smsCode = `인증번호 ${CODE_LENGTH}자리를 입력해 주세요.`;
    }
    if (password.length < PASSWORD_MIN_LENGTH) {
      inputErrors.newPassword = `비밀번호를 ${PASSWORD_MIN_LENGTH}자 이상 입력해 주세요.`;
    }
    setFieldErrors(inputErrors);
    setConfirmationTouched(true);
    if (Object.keys(inputErrors).length > 0 || mismatched) {
      return;
    }
    setSubmitting(true);
    try {
      await completePasswordReset({
        resetToken: reset.resetToken,
        smsCode: code,
        newPassword: password,
        passwordConfirmation,
      });
      onCompleted();
    } catch (error) {
      setSubmitting(false);
      const errorCode = getErrorCode(error);
      const serverFieldErrors = getFieldErrors(error);
      if (
        errorCode === "VALIDATION_FAILED" &&
        Object.keys(serverFieldErrors).length === 0
      ) {
        // 칸 이름이 없는 400은 인증번호가 틀렸거나 만료된 것이다.
        setFieldErrors({ smsCode: getErrorMessage(error) });
        return;
      }
      setFieldErrors(serverFieldErrors);
      setBlocked(errorCode === "RATE_LIMITED");
      setErrorMessage(getErrorMessage(error));
    }
  }

  return (
    <SignupForm onSubmit={handleSubmit} noValidate>
      <Alert tone="info">{message}</Alert>
      {/* 가입 여부를 알려 주지 않으므로, 이메일을 잘못 썼는지 직접 볼 수 있게 한다. */}
      <p>
        입력한 이메일 <strong>{email}</strong>
      </p>
      <FormField
        id="password-reset-code"
        label="인증번호"
        helperText={
          closed ? undefined : `남은 시간 ${formatSeconds(remaining)}`
        }
        error={expired ? "인증 시간이 만료되었습니다." : fieldErrors.smsCode}
      >
        <Input
          inputMode="numeric"
          autoComplete="one-time-code"
          maxLength={CODE_LENGTH}
          value={code}
          onChange={(event) => setCode(event.target.value.replace(/\D/g, ""))}
          disabled={closed}
          required
        />
      </FormField>
      {!closed && (
        <Button
          variant="secondary"
          onClick={handleResend}
          loading={resending}
          disabled={submitting || resendWait > 0}
          fullWidth
        >
          {resendWait > 0
            ? `인증번호 다시 받기 (${resendWait}초 뒤)`
            : "인증번호 다시 받기"}
        </Button>
      )}
      <FormField
        id="password-reset-password"
        label="새 비밀번호"
        helperText={`${PASSWORD_MIN_LENGTH}자 이상 입력해 주세요.`}
        error={fieldErrors.newPassword}
      >
        <PasswordInput
          autoComplete="new-password"
          value={password}
          onChange={(event) => setPassword(event.target.value)}
          disabled={closed}
          required
        />
      </FormField>
      <FormField
        id="password-reset-password-confirmation"
        label="새 비밀번호 확인"
        error={
          confirmationTouched && mismatched
            ? PASSWORD_MISMATCH_MESSAGE
            : fieldErrors.passwordConfirmation
        }
      >
        <PasswordInput
          autoComplete="new-password"
          value={passwordConfirmation}
          onChange={(event) => setPasswordConfirmation(event.target.value)}
          onBlur={() => setConfirmationTouched(passwordConfirmation !== "")}
          disabled={closed}
          required
        />
      </FormField>
      {errorMessage && <Alert tone="error">{errorMessage}</Alert>}
      {closed ? (
        <Button onClick={onRestart} fullWidth>
          처음부터 다시 하기
        </Button>
      ) : (
        <>
          <Button
            type="submit"
            loading={submitting}
            disabled={resending}
            fullWidth
          >
            비밀번호 변경
          </Button>
          <Button
            variant="ghost"
            onClick={onRestart}
            disabled={submitting || resending}
          >
            이메일 다시 입력
          </Button>
        </>
      )}
      <Hint>
        문자가 오지 않나요? 이메일을 확인하거나, 휴대전화 번호가 바뀌었다면 인사
        담당자에게 등록 번호 수정을 요청해 주세요.
      </Hint>
    </SignupForm>
  );
}
