import { useState } from "react";
import { requestPasswordReset } from "../../../api/authApi";
import { getErrorMessage, getFieldErrors } from "../../../api/errorMessage";
import Alert from "../../../components/feedback/Alert";
import Button from "../../../components/form/Button";
import FormField from "../../../components/form/FormField";
import Input from "../../../components/form/Input";
import SignupForm from "../signup/SignupForm";

/**
 * 재설정 1단계: 이메일을 받아 인증번호를 요청한다(API-AUTH-017).
 * @param {{ email: string, onEmailChange: (email: string) => void, onRequested: (reset: { resetToken: string, expiresAt: string, resendAvailableAt: string, message: string }) => void }} props
 */
export default function EmailStep({ email, onEmailChange, onRequested }) {
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState("");
  const [fieldErrors, setFieldErrors] = useState({});

  async function handleSubmit(event) {
    event.preventDefault();
    if (submitting) {
      return;
    }
    setSubmitting(true);
    setErrorMessage("");
    setFieldErrors({});
    try {
      onRequested(await requestPasswordReset(email));
    } catch (error) {
      setFieldErrors(getFieldErrors(error));
      setErrorMessage(getErrorMessage(error));
      setSubmitting(false);
    }
  }

  return (
    <SignupForm onSubmit={handleSubmit} noValidate>
      <FormField
        id="password-reset-email"
        label="이메일"
        helperText="회사에 등록된 휴대전화로 인증번호를 보내요."
        error={fieldErrors.email}
      >
        <Input
          type="email"
          autoComplete="username"
          value={email}
          onChange={(event) => onEmailChange(event.target.value)}
          required
        />
      </FormField>
      {errorMessage && <Alert tone="error">{errorMessage}</Alert>}
      <Button type="submit" loading={submitting} fullWidth>
        인증번호 받기
      </Button>
    </SignupForm>
  );
}
