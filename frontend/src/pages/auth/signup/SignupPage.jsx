import { useState } from "react";
import { Link, Navigate, useNavigate } from "react-router";
import styled from "styled-components";
import { useAuth } from "../../../auth/AuthContext";
import { getHomePath } from "../../../auth/roles";
import AuthLayout from "../../../layouts/AuthLayout";
import AccountStep from "./AccountStep";
import AffiliationStep from "./AffiliationStep";
import PhoneStep from "./PhoneStep";

const LoginLink = styled(Link)`
  font-weight: var(--font-weight-semibold);
  color: var(--color-brand);
`;

const Hint = styled.p`
  margin-block-start: var(--space-xs);
  font-size: var(--font-size-caption);
  line-height: var(--line-height-caption);
  color: var(--color-text-muted);
`;

const STEP_DESCRIPTIONS = {
  affiliation: "1/3 · 기업코드와 사번으로 소속을 확인해 주세요.",
  phone: "2/3 · 휴대전화로 본인 확인을 해 주세요.",
  account: "3/3 · 약관에 동의하고 계정을 만들어 주세요.",
};

/**
 * 임직원 회원가입 화면(AUTH-03). 소속 확인 → 휴대전화 인증 → 약관 동의와 계정 만들기 순서로 진행한다.
 * 증표는 이 화면의 상태에만 둔다. 새로고침하면 처음부터 다시 한다.
 */
export default function SignupPage() {
  const { status, account } = useAuth();
  const navigate = useNavigate();
  const [affiliation, setAffiliation] = useState(null);
  const [signupToken, setSignupToken] = useState(null);
  const [notice, setNotice] = useState("");

  if (status === "authenticated") {
    return <Navigate to={getHomePath(account.role)} replace />;
  }

  function restart(message) {
    setAffiliation(null);
    setSignupToken(null);
    setNotice(message);
  }

  let step = "affiliation";
  if (signupToken !== null) {
    step = "account";
  } else if (affiliation !== null) {
    step = "phone";
  }

  return (
    <AuthLayout
      title="회원가입"
      description={STEP_DESCRIPTIONS[step]}
      footer={
        <>
          <p>
            이미 계정이 있나요?{" "}
            <LoginLink to="/login">기존 계정으로 로그인</LoginLink>
          </p>
          <Hint>
            이전 직장에서 TEAM·WELL을 이용하셨다면, 사용하던 계정으로 로그인해
            주세요.
          </Hint>
        </>
      }
    >
      {step === "affiliation" && (
        <AffiliationStep notice={notice} onVerified={setAffiliation} />
      )}
      {step === "phone" && (
        <PhoneStep
          affiliation={affiliation}
          onConfirmed={setSignupToken}
          onExpired={restart}
        />
      )}
      {step === "account" && (
        <AccountStep
          signupToken={signupToken}
          onCompleted={() =>
            navigate("/login", {
              replace: true,
              state: { signupCompleted: true },
            })
          }
          onExpired={restart}
        />
      )}
    </AuthLayout>
  );
}
