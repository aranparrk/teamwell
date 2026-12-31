import { useState } from "react";
import { Link, Navigate, useNavigate } from "react-router";
import styled from "styled-components";
import { useAuth } from "../../../auth/AuthContext";
import { getHomePath } from "../../../auth/roles";
import AuthLayout from "../../../layouts/AuthLayout";
import EmailStep from "./EmailStep";
import NewPasswordStep from "./NewPasswordStep";

const LoginLink = styled(Link)`
  font-weight: var(--font-weight-semibold);
  color: var(--color-brand);
`;

/**
 * 비밀번호 재설정 화면(AUTH-01). 이메일 입력 → 인증번호와 새 비밀번호 입력 순서로 진행한다.
 * 가입된 이메일인지는 화면에서도 알려 주지 않는다. 증표는 이 화면의 상태에만 둬서 새로고침하면 처음부터 다시 한다.
 */
export default function PasswordResetPage() {
  const { status, account } = useAuth();
  const navigate = useNavigate();
  const [email, setEmail] = useState("");
  const [reset, setReset] = useState(null);

  if (status === "authenticated") {
    return <Navigate to={getHomePath(account.role)} replace />;
  }

  return (
    <AuthLayout
      title="비밀번호 재설정"
      description={
        reset === null
          ? "1/2 · 로그인할 때 쓰는 이메일을 입력해 주세요."
          : "2/2 · 문자로 받은 인증번호와 새 비밀번호를 입력해 주세요."
      }
      footer={
        <p>
          비밀번호가 기억났나요? <LoginLink to="/login">로그인</LoginLink>
        </p>
      }
    >
      {reset === null ? (
        <EmailStep
          email={email}
          onEmailChange={setEmail}
          onRequested={setReset}
        />
      ) : (
        <NewPasswordStep
          email={email}
          reset={reset}
          onCompleted={() =>
            navigate("/login", {
              replace: true,
              state: { passwordResetCompleted: true },
            })
          }
          onRestart={() => setReset(null)}
        />
      )}
    </AuthLayout>
  );
}
