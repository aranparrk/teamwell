import { useState } from "react";
import { LogIn } from "lucide-react";
import { Navigate, useLocation, useNavigate } from "react-router";
import styled from "styled-components";
import { issueDevToken } from "../../api/authApi";
import { getErrorMessage } from "../../api/errorMessage";
import { useAuth } from "../../auth/AuthContext";
import { getHomePath } from "../../auth/roles";
import Icon from "../../components/Icon";
import Alert from "../../components/feedback/Alert";
import Button from "../../components/form/Button";
import FormField from "../../components/form/FormField";
import Select from "../../components/form/Select";
import AuthLayout from "../../layouts/AuthLayout";

// 백엔드 시드 계정(backend/README.md). 모두 가짜 값이다.
const SEED_ACCOUNTS = [
  { value: "operator@teamwell.test", label: "운영자 · operator@teamwell.test" },
  { value: "hr@teamwell.test", label: "인사 담당자 · hr@teamwell.test" },
  {
    value: "health@teamwell.test",
    label: "보건 담당자 · health@teamwell.test",
  },
  {
    value: "employee1@teamwell.test",
    label: "임직원 · employee1@teamwell.test",
  },
  {
    value: "employee2@teamwell.test",
    label: "임직원 · employee2@teamwell.test",
  },
];

const Form = styled.form`
  display: grid;
  gap: var(--space-lg);
`;

/**
 * 개발용 로그인 화면. 시드 계정을 고르면 개발용 토큰(POST /api/v1/dev/tokens)으로 로그인한다.
 * 백엔드가 local 프로필일 때만 동작한다.
 * TODO(#55): 진짜 로그인 화면(AUTH-01, API-AUTH-001)이 생기면 이 화면을 바꾼다.
 */
export default function DevLoginPage() {
  const { status, account, signIn } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [email, setEmail] = useState(SEED_ACCOUNTS[0].value);
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState("");

  if (status === "authenticated") {
    return <Navigate to={getHomePath(account.role)} replace />;
  }

  async function handleSubmit(event) {
    event.preventDefault();
    setSubmitting(true);
    setErrorMessage("");
    try {
      const loginData = await issueDevToken(email);
      signIn(loginData);
      // 로그인 전에 가려던 화면이 있으면 그리로, 없으면 역할별 첫 화면으로 보낸다.
      const from = location.state?.from?.pathname;
      navigate(from ?? getHomePath(loginData.role), { replace: true });
    } catch (error) {
      setErrorMessage(getErrorMessage(error));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AuthLayout
      title="개발용 로그인"
      description="시드 계정을 골라 로그인합니다. 백엔드를 local 프로필로 켜야 동작해요."
    >
      <Form onSubmit={handleSubmit}>
        <FormField id="dev-login-email" label="시드 계정">
          <Select
            id="dev-login-email"
            options={SEED_ACCOUNTS}
            value={email}
            onChange={(event) => setEmail(event.target.value)}
          />
        </FormField>
        {errorMessage && <Alert tone="error">{errorMessage}</Alert>}
        <Button
          type="submit"
          loading={submitting}
          leftIcon={<Icon icon={LogIn} size="menu" />}
          fullWidth
        >
          로그인
        </Button>
      </Form>
    </AuthLayout>
  );
}
