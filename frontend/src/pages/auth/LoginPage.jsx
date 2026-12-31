import { useRef, useState } from "react";
import { LogIn } from "lucide-react";
import { Link, Navigate, useLocation, useNavigate } from "react-router";
import styled from "styled-components";
import { login } from "../../api/authApi";
import {
  getErrorCode,
  getErrorMessage,
  getFieldErrors,
} from "../../api/errorMessage";
import { useAuth } from "../../auth/AuthContext";
import { getHomePath } from "../../auth/roles";
import Icon from "../../components/Icon";
import Alert from "../../components/feedback/Alert";
import Button from "../../components/form/Button";
import FormField from "../../components/form/FormField";
import Input from "../../components/form/Input";
import PasswordInput from "../../components/form/PasswordInput";
import AuthLayout from "../../layouts/AuthLayout";
import GoogleButton from "./google/GoogleButton";
import useGoogleStart from "./google/useGoogleStart";

const Form = styled.form`
  display: grid;
  gap: var(--space-lg);
`;

const Footer = styled.div`
  display: grid;
  gap: var(--space-sm);
`;

const FooterLink = styled(Link)`
  font-weight: var(--font-weight-semibold);
  color: var(--color-brand);
`;

const DevLink = styled(Link)`
  font-size: var(--font-size-caption);
  color: var(--color-text-muted);
`;

/**
 * 로그인 화면(AUTH-01, API-AUTH-001·002). 네 역할이 같은 화면을 쓰고, 로그인 후 역할별 첫 화면으로 간다.
 */
export default function LoginPage() {
  const { status, account, signIn } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const passwordRef = useRef(null);
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState("");
  const [fieldErrors, setFieldErrors] = useState({});
  const { starting, startGoogle } = useGoogleStart();

  if (status === "authenticated") {
    return <Navigate to={getHomePath(account.role)} replace />;
  }

  async function handleSubmit(event) {
    event.preventDefault();
    // 로그인 버튼을 여러 번 눌러도 요청은 한 번만 보낸다(AUTH 명세 001: 중복 클릭 억제).
    if (submitting) {
      return;
    }
    setSubmitting(true);
    setErrorMessage("");
    setFieldErrors({});
    try {
      const loginData = await login({ email, password });
      signIn(loginData);
      // 로그인 전에 가려던 화면이 있으면 그리로, 없으면 역할별 첫 화면으로 보낸다.
      const from = location.state?.from?.pathname;
      navigate(from ?? getHomePath(loginData.role), { replace: true });
    } catch (error) {
      // 마지막 실패는 잠금(RATE_LIMITED)으로 온다. 이때도 틀린 비밀번호를 비운다.
      if (
        ["INVALID_CREDENTIALS", "RATE_LIMITED"].includes(getErrorCode(error))
      ) {
        // 무엇이 틀렸는지 알려 주지 않고, 비밀번호만 비운 뒤 다시 입력하게 한다(AUTH 명세 001).
        setPassword("");
        passwordRef.current?.focus();
      }
      setFieldErrors(getFieldErrors(error));
      setErrorMessage(getErrorMessage(error));
    } finally {
      setSubmitting(false);
    }
  }

  async function handleGoogleLogin() {
    setErrorMessage("");
    setFieldErrors({});
    try {
      await startGoogle({ purpose: "LOGIN" });
    } catch (error) {
      setErrorMessage(getErrorMessage(error));
    }
  }

  return (
    <AuthLayout
      title="로그인"
      description="TEAM·WELL 계정 이메일과 비밀번호를 입력해 주세요."
      footer={
        <Footer>
          <p>
            처음 이용하시나요? <FooterLink to="/signup">회원가입</FooterLink>
          </p>
          <p>
            비밀번호를 잊으셨나요?{" "}
            <FooterLink to="/password-reset">비밀번호 재설정</FooterLink>
          </p>
          {/* 개발용 로그인은 내 PC 개발 서버(npm run dev)에서만 보인다. 배포 빌드에는 없다. */}
          {import.meta.env.DEV && (
            <DevLink to="/dev-login">개발용 로그인(시드 계정)</DevLink>
          )}
        </Footer>
      }
    >
      {location.state?.signupCompleted && !errorMessage && (
        <Alert tone="success">가입이 완료되었습니다.</Alert>
      )}
      {location.state?.reaffiliationCompleted && !errorMessage && (
        <Alert tone="success">
          쓰던 계정이 새 회사에 연결되었습니다. 다시 로그인해 주세요.
        </Alert>
      )}
      {location.state?.passwordResetCompleted && !errorMessage && (
        <Alert tone="success">비밀번호가 변경되었습니다.</Alert>
      )}
      <Form onSubmit={handleSubmit} noValidate>
        <FormField id="login-email" label="이메일" error={fieldErrors.email}>
          <Input
            type="email"
            autoComplete="username"
            value={email}
            onChange={(event) => setEmail(event.target.value)}
            required
          />
        </FormField>
        <FormField
          id="login-password"
          label="비밀번호"
          error={fieldErrors.password}
        >
          <PasswordInput
            ref={passwordRef}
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
          disabled={starting}
          leftIcon={<Icon icon={LogIn} size="menu" />}
          fullWidth
        >
          로그인
        </Button>
        <GoogleButton
          loading={starting}
          disabled={submitting}
          onClick={handleGoogleLogin}
          fullWidth
        >
          Google로 로그인
        </GoogleButton>
      </Form>
    </AuthLayout>
  );
}
