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
import SignupForm from "./SignupForm";
import TermsAgreement from "./TermsAgreement";

const PASSWORD_MIN_LENGTH = 15;
const PASSWORD_MISMATCH_MESSAGE = "비밀번호가 일치하지 않습니다.";

/**
 * 가입 3단계: 약관에 동의하고 이메일·비밀번호로 계정을 만든다(AUTH-03-02, API-AUTH-012·013).
 * @param {{ signupToken: string, onCompleted: () => void, onExpired: (message: string) => void }} props
 */
export default function AccountStep({ signupToken, onCompleted, onExpired }) {
  const [terms, setTerms] = useState(null);
  const [termsError, setTermsError] = useState("");
  const [agreedCodes, setAgreedCodes] = useState([]);
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [passwordConfirmation, setPasswordConfirmation] = useState("");
  const [confirmationTouched, setConfirmationTouched] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState("");
  const [fieldErrors, setFieldErrors] = useState({});

  // 값이 바뀔 때마다 약관을 다시 받는다.
  const [termsRequestNo, setTermsRequestNo] = useState(0);

  useEffect(() => {
    let ignored = false;
    getTerms().then(
      (loaded) => !ignored && setTerms(loaded),
      (error) => !ignored && setTermsError(getErrorMessage(error)),
    );
    return () => {
      ignored = true;
    };
  }, [termsRequestNo]);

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

  async function handleSubmit(event) {
    event.preventDefault();
    if (submitting || !requiredAgreed) {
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
        consents: terms
          .filter(({ termCode }) => agreedCodes.includes(termCode))
          .map(({ termCode, termVersion }) => ({ termCode, termVersion })),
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
      setFieldErrors(getFieldErrors(error));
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
        disabled={!requiredAgreed}
        fullWidth
      >
        가입하기
      </Button>
    </SignupForm>
  );
}
