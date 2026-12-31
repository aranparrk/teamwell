import { useState } from "react";
import { reaffiliate, verifyReaffiliationIdentity } from "../../../api/authApi";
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
import GoogleButton from "../google/GoogleButton";
import useGoogleStart from "../google/useGoogleStart";
import pickProfileErrors from "../signup/pickProfileErrors";
import SignupForm from "../signup/SignupForm";
import useReaffiliationFinish from "./useReaffiliationFinish";

/**
 * 이전 회사에서 쓰던 계정의 주인인지 확인하고 새 회사에 연결한다(API-AUTH-015·016).
 * Google로 확인하면 Google 화면에 다녀온 뒤 GoogleCompletePage가 연결을 마무리한다.
 * @param {{ signupToken: string, profile?: object, expired?: boolean, initialErrorMessage?: string, onExpired: (message: string) => void, onProfileRejected?: (fieldErrors: Record<string, string>) => void }} props
 */
export default function ReaffiliationStep({
  signupToken,
  profile,
  expired = false,
  initialErrorMessage = "",
  onExpired,
  onProfileRejected,
}) {
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState(initialErrorMessage);
  const [fieldErrors, setFieldErrors] = useState({});
  const { starting, startGoogle } = useGoogleStart();
  const finishReaffiliation = useReaffiliationFinish();

  function showError(error) {
    if (getErrorCode(error) === "AUTH_REQUIRED") {
      onExpired(getErrorMessage(error));
      return;
    }
    const nextFieldErrors = getFieldErrors(error);
    const profileErrors = pickProfileErrors(nextFieldErrors);
    if (onProfileRejected && Object.keys(profileErrors).length > 0) {
      // 명부 정보 칸은 앞 단계에 있으므로 그 단계로 돌아가 보여 준다.
      onProfileRejected(profileErrors);
      return;
    }
    setFieldErrors(nextFieldErrors);
    setErrorMessage(getErrorMessage(error));
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (submitting || expired) {
      return;
    }
    setErrorMessage("");
    setFieldErrors({});
    setSubmitting(true);
    try {
      const { accountProofToken } = await verifyReaffiliationIdentity({
        email,
        password,
      });
      const result = await reaffiliate({
        signupToken,
        accountProofToken,
        profile,
      });
      finishReaffiliation(result);
    } catch (error) {
      setSubmitting(false);
      // 마지막 실패는 잠금(RATE_LIMITED)으로 온다. 이때도 틀린 비밀번호를 비운다.
      if (
        ["INVALID_CREDENTIALS", "RATE_LIMITED"].includes(getErrorCode(error))
      ) {
        setPassword("");
      }
      showError(error);
    }
  }

  async function handleGoogle() {
    setErrorMessage("");
    setFieldErrors({});
    try {
      await startGoogle({ purpose: "REAFFILIATION", signupToken, profile });
    } catch (error) {
      showError(error);
    }
  }

  return (
    <SignupForm onSubmit={handleSubmit} noValidate>
      <p>
        이전 회사에서 쓰던 계정으로 본인 확인을 하면 새 회사에 연결돼요. 내 검진
        기록은 그대로 볼 수 있어요.
      </p>
      <FormField
        id="reaffiliation-email"
        label="쓰던 계정의 이메일"
        error={fieldErrors.email}
      >
        <Input
          type="email"
          autoComplete="username"
          value={email}
          onChange={(event) => setEmail(event.target.value)}
          required
        />
      </FormField>
      <FormField
        id="reaffiliation-password"
        label="비밀번호"
        error={fieldErrors.password}
      >
        <PasswordInput
          autoComplete="current-password"
          value={password}
          onChange={(event) => setPassword(event.target.value)}
          required
        />
      </FormField>
      {errorMessage && <Alert tone="error">{errorMessage}</Alert>}
      <Button
        type="submit"
        loading={submitting}
        disabled={expired || starting}
        fullWidth
      >
        본인 확인하고 연결하기
      </Button>
      <GoogleButton
        loading={starting}
        disabled={expired || submitting}
        onClick={handleGoogle}
        fullWidth
      >
        Google로 확인하고 연결
      </GoogleButton>
    </SignupForm>
  );
}
