import { useEffect, useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router";
import styled from "styled-components";
import { verifyInvitation } from "../../../api/authApi";
import { getErrorMessage } from "../../../api/errorMessage";
import { useAuth } from "../../../auth/AuthContext";
import Alert from "../../../components/feedback/Alert";
import EmptyState from "../../../components/feedback/EmptyState";
import ErrorState from "../../../components/feedback/ErrorState";
import Spinner from "../../../components/feedback/Spinner";
import Button from "../../../components/form/Button";
import AuthLayout from "../../../layouts/AuthLayout";
import formatSeconds from "../signup/formatSeconds";
import JoinStep from "../signup/JoinStep";
import useCountdown from "../signup/useCountdown";
import ProfileStep from "./ProfileStep";

const LoginLink = styled(Link)`
  font-weight: var(--font-weight-semibold);
  color: var(--color-brand);
`;

const EXPIRED_MESSAGE =
  "초대 링크가 만료되었습니다. 운영자에게 초대 메일 재발송을 요청해 주세요.";

// 쓸 수 없는 링크의 안내 문구(AUTH-02 3장)
const UNUSABLE_MESSAGES = {
  EXPIRED: EXPIRED_MESSAGE,
  REVOKED: "이 초대 링크는 취소되었습니다. 운영자에게 문의해 주세요.",
  USED: "이미 사용된 초대 링크입니다.",
  INVALID:
    "초대 링크를 확인할 수 없습니다. 메일에 있는 링크를 다시 눌러 주세요.",
};

/**
 * 최초 인사 담당자 초대 가입 화면(AUTH-02). 초대 메일의 링크로 들어온다.
 * 링크 확인 → 명부 정보 입력 → 계정 만들기(또는 쓰던 계정 연결) 순서로 진행한다.
 */
export default function InvitationAcceptPage() {
  const { status, signOut } = useAuth();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const invitationToken = searchParams.get("token") ?? "";

  const [invitation, setInvitation] = useState(null);
  const [errorMessage, setErrorMessage] = useState("");
  const [profile, setProfile] = useState({});
  const [profileErrors, setProfileErrors] = useState({});
  const [step, setStep] = useState("profile");
  // 값이 바뀔 때마다 링크를 다시 확인한다.
  const [verifyRequestNo, setVerifyRequestNo] = useState(0);
  const remaining = useCountdown(invitation?.expiresAt ?? null);

  useEffect(() => {
    if (!invitationToken) {
      return undefined;
    }
    let ignored = false;
    verifyInvitation(invitationToken).then(
      (verified) => !ignored && setInvitation(verified),
      (error) => !ignored && setErrorMessage(getErrorMessage(error)),
    );
    return () => {
      ignored = true;
    };
  }, [invitationToken, verifyRequestNo]);

  function verifyAgain() {
    setErrorMessage("");
    setInvitation(null);
    setVerifyRequestNo((prev) => prev + 1);
  }

  if (status === "authenticated") {
    return (
      <AuthLayout
        title="인사 담당자 가입"
        description="이미 로그인되어 있어요. 초대받은 분이 새로 가입하려면 먼저 로그아웃해 주세요."
      >
        <Button onClick={signOut} fullWidth>
          로그아웃하고 계속하기
        </Button>
      </AuthLayout>
    );
  }

  if (errorMessage) {
    return (
      <AuthLayout title="인사 담당자 가입">
        <ErrorState
          title="초대 링크를 확인하지 못했어요"
          description={errorMessage}
          onRetry={verifyAgain}
        />
      </AuthLayout>
    );
  }

  const linkStatus = invitationToken ? invitation?.status : "INVALID";
  if (status === "loading" || linkStatus === undefined) {
    return (
      <AuthLayout title="인사 담당자 가입">
        <p>
          <Spinner label={null} /> 초대 링크를 확인하고 있습니다.
        </p>
      </AuthLayout>
    );
  }
  if (linkStatus !== "VALID") {
    return (
      <AuthLayout title="인사 담당자 가입">
        <EmptyState
          title={UNUSABLE_MESSAGES[linkStatus]}
          action={
            linkStatus === "USED" && (
              <LoginLink to="/login">로그인 화면으로 이동</LoginLink>
            )
          }
        />
      </AuthLayout>
    );
  }

  // 작성 중에 만료되면 입력한 값은 그대로 두고 버튼만 막는다(AUTH-02 3장).
  const expired = remaining === 0;

  return (
    <AuthLayout
      title="인사 담당자 가입"
      description={
        step === "profile"
          ? "1/2 · 초대 정보를 확인하고 내 정보를 입력해 주세요."
          : "2/2 · 새 계정을 만들거나 쓰던 계정을 연결해 주세요."
      }
    >
      {expired ? (
        <Alert tone="error">{EXPIRED_MESSAGE}</Alert>
      ) : (
        <p>남은 시간 {formatSeconds(remaining)}</p>
      )}
      {step === "profile" ? (
        <ProfileStep
          invitation={invitation}
          initialProfile={profile}
          initialErrors={profileErrors}
          expired={expired}
          onSubmitted={(submitted) => {
            setProfile(submitted);
            setProfileErrors({});
            setStep("account");
          }}
        />
      ) : (
        <>
          <JoinStep
            signupToken={invitation.signupToken}
            profile={profile}
            expired={expired}
            onCompleted={() =>
              navigate("/login", {
                replace: true,
                state: { signupCompleted: true },
              })
            }
            // 그사이 취소됐거나 이미 쓴 링크일 수 있으므로 다시 확인해 정확한 이유를 보여 준다.
            onExpired={verifyAgain}
            onProfileRejected={(errors) => {
              setProfileErrors(errors);
              setStep("profile");
            }}
          />
          <Button variant="ghost" onClick={() => setStep("profile")}>
            내 정보 다시 입력
          </Button>
        </>
      )}
    </AuthLayout>
  );
}
