import { useEffect, useState } from "react";
import { getTerms, register } from "../../../api/authApi";
import {
  getErrorCode,
  getErrorMessage,
  getFieldErrors,
} from "../../../api/errorMessage";
import Alert from "../../../components/feedback/Alert";
import ErrorState from "../../../components/feedback/ErrorState";
import Spinner from "../../../components/feedback/Spinner";
import Button from "../../../components/form/Button";
import FormField from "../../../components/form/FormField";
import Input from "../../../components/form/Input";
import PasswordInput from "../../../components/form/PasswordInput";
import GoogleButton from "../google/GoogleButton";
import useGoogleStart from "../google/useGoogleStart";
import SignupForm from "./SignupForm";
import TermsAgreement from "./TermsAgreement";

const PASSWORD_MIN_LENGTH = 15;
const PASSWORD_MISMATCH_MESSAGE = "비밀번호가 일치하지 않습니다.";
// 매번 새 배열을 만들면 약관을 계속 다시 불러오게 되므로 하나를 함께 쓴다.
const NO_CONSENTS = [];
const PROFILE_FIELD_PREFIX = "profile.";

// 서버는 명부 정보 칸의 오류를 "profile.phoneNumber"처럼 준다. 앞부분을 떼고 칸 이름만 남긴다.
function pickProfileErrors(fieldErrors) {
  return Object.fromEntries(
    Object.entries(fieldErrors)
      .filter(([field]) => field.startsWith(PROFILE_FIELD_PREFIX))
      .map(([field, message]) => [
        field.slice(PROFILE_FIELD_PREFIX.length),
        message,
      ]),
  );
}

/**
 * 가입 마지막 단계: 약관에 동의하고 이메일·비밀번호나 Google로 계정을 만든다(AUTH-02-02·AUTH-03-02, API-AUTH-012~014).
 * Google로 가입하면 Google 화면에 다녀온 뒤 GoogleCompletePage가 가입을 마무리한다.
 * initialConsents, initialErrorMessage는 Google에서 돌아와 이어서 가입할 때만 쓴다.
 * profile, expired, onProfileRejected는 최초 인사 담당자 가입에서만 쓴다.
 * @param {{ signupToken: string, profile?: object, expired?: boolean, initialConsents?: Array<{ termCode: string, termVersion: string }>, initialErrorMessage?: string, onCompleted: () => void, onExpired: (message: string) => void, onProfileRejected?: (fieldErrors: Record<string, string>) => void }} props
 */
export default function AccountStep({
  signupToken,
  profile,
  expired = false,
  initialConsents = NO_CONSENTS,
  initialErrorMessage = "",
  onCompleted,
  onExpired,
  onProfileRejected,
}) {
  const [terms, setTerms] = useState(null);
  const [termsError, setTermsError] = useState("");
  const [agreedCodes, setAgreedCodes] = useState([]);
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [passwordConfirmation, setPasswordConfirmation] = useState("");
  const [confirmationTouched, setConfirmationTouched] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState(initialErrorMessage);
  const [fieldErrors, setFieldErrors] = useState({});

  const { starting, startGoogle } = useGoogleStart();

  // 값이 바뀔 때마다 약관을 다시 받는다.
  const [termsRequestNo, setTermsRequestNo] = useState(0);

  useEffect(() => {
    let ignored = false;
    getTerms().then(
      (loaded) => {
        if (ignored) {
          return;
        }
        setTerms(loaded);
        // 전에 동의한 약관이라도 그사이 버전이 바뀌었으면 다시 동의받는다.
        setAgreedCodes(
          loaded
            .filter((term) =>
              initialConsents.some(
                ({ termCode, termVersion }) =>
                  termCode === term.termCode &&
                  termVersion === term.termVersion,
              ),
            )
            .map(({ termCode }) => termCode),
        );
      },
      (error) => !ignored && setTermsError(getErrorMessage(error)),
    );
    return () => {
      ignored = true;
    };
  }, [termsRequestNo, initialConsents]);

  function reloadTerms() {
    setTermsError("");
    setTerms(null);
    setAgreedCodes([]);
    setTermsRequestNo((prev) => prev + 1);
  }

  if (termsError) {
    return (
      <ErrorState
        title="약관을 불러오지 못했어요"
        description={termsError}
        onRetry={reloadTerms}
      />
    );
  }
  if (terms === null) {
    return <Spinner label="약관을 불러오고 있어요." />;
  }

  const requiredAgreed = terms.every(
    ({ termCode, required }) => !required || agreedCodes.includes(termCode),
  );
  const mismatched = password !== passwordConfirmation;
  const consents = terms
    .filter(({ termCode }) => agreedCodes.includes(termCode))
    .map(({ termCode, termVersion }) => ({ termCode, termVersion }));

  async function handleGoogleSignup() {
    setErrorMessage("");
    setFieldErrors({});
    try {
      await startGoogle({ purpose: "SIGNUP", signupToken, consents, profile });
    } catch (error) {
      if (getErrorCode(error) === "AUTH_REQUIRED") {
        onExpired(getErrorMessage(error));
        return;
      }
      setErrorMessage(getErrorMessage(error));
    }
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (submitting || expired || !requiredAgreed) {
      return;
    }
    setErrorMessage("");
    setFieldErrors({});
    if (password.length < PASSWORD_MIN_LENGTH) {
      setFieldErrors({
        password: `비밀번호를 ${PASSWORD_MIN_LENGTH}자 이상 입력해 주세요.`,
      });
      return;
    }
    if (mismatched) {
      setConfirmationTouched(true);
      return;
    }
    setSubmitting(true);
    try {
      await register({
        signupToken,
        email,
        password,
        passwordConfirmation,
        consents,
        profile,
      });
      onCompleted();
    } catch (error) {
      setSubmitting(false);
      const errorCode = getErrorCode(error);
      if (errorCode === "AUTH_REQUIRED") {
        onExpired(getErrorMessage(error));
        return;
      }
      if (errorCode === "DUPLICATE_RESOURCE") {
        setFieldErrors({ email: getErrorMessage(error) });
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
      if (errorCode === "INVALID_STATE") {
        // 약관이 바뀌었을 수 있으므로 최신 약관을 다시 받아 새로 동의하게 한다.
        reloadTerms();
      }
    }
  }

  return (
    <SignupForm onSubmit={handleSubmit} noValidate>
      <TermsAgreement
        terms={terms}
        agreedCodes={agreedCodes}
        onChange={setAgreedCodes}
      />
      <FormField
        id="signup-email"
        label="이메일"
        helperText="로그인할 때 쓸 이메일이에요."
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
        id="signup-password"
        label="비밀번호"
        helperText={`${PASSWORD_MIN_LENGTH}자 이상 입력해 주세요.`}
        error={fieldErrors.password}
      >
        <PasswordInput
          autoComplete="new-password"
          value={password}
          onChange={(event) => setPassword(event.target.value)}
          required
        />
      </FormField>
      <FormField
        id="signup-password-confirmation"
        label="비밀번호 확인"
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
          required
        />
      </FormField>
      {errorMessage && <Alert tone="error">{errorMessage}</Alert>}
      <Button
        type="submit"
        loading={submitting}
        disabled={expired || !requiredAgreed || starting}
        fullWidth
      >
        가입하기
      </Button>
      <GoogleButton
        loading={starting}
        disabled={expired || !requiredAgreed || submitting}
        onClick={handleGoogleSignup}
        fullWidth
      >
        Google로 가입
      </GoogleButton>
    </SignupForm>
  );
}
