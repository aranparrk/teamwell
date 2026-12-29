import { useEffect, useRef, useState } from "react";
import { Link, useNavigate } from "react-router";
import styled from "styled-components";
import {
  exchangeGoogleResult,
  reaffiliate,
  registerWithGoogle,
} from "../../../api/authApi";
import { getErrorCode, getErrorMessage } from "../../../api/errorMessage";
import { useAuth } from "../../../auth/AuthContext";
import { getHomePath } from "../../../auth/roles";
import EmptyState from "../../../components/feedback/EmptyState";
import Spinner from "../../../components/feedback/Spinner";
import AuthLayout from "../../../layouts/AuthLayout";
import useReaffiliationFinish from "../reaffiliation/useReaffiliationFinish";
import JoinStep from "../signup/JoinStep";

const NextLink = styled(Link)`
  font-weight: var(--font-weight-semibold);
  color: var(--color-brand);
`;

const UNFINISHED_MESSAGES = {
  CANCELLED: "Google 인증을 취소했어요.",
  FAILED: "Google 인증에 실패했어요. 잠시 후 다시 시도해 주세요.",
};

const LOGIN_LINK = { to: "/login", label: "로그인 화면으로 이동" };
const MY_PAGE_LINK = { to: "/my-page", label: "마이페이지로 이동" };
const SIGNUP_LINK = { to: "/signup", label: "회원가입 다시 하기" };

const PROFILE_REJECTED_MESSAGE =
  "입력한 내 정보를 다시 확인해야 해요. 초대 메일에 있는 링크를 다시 눌러 주세요.";

/**
 * Google에서 돌아오는 화면(API-AUTH-003이 보내는 주소). 결과를 한 번 교환해 로그인·가입·재소속·연결을 마무리한다.
 * 가입이나 재소속을 하다가 취소하거나 실패하면 문자 인증부터 다시 하지 않도록 마지막 단계를 이 화면에서 이어서 보여 준다.
 */
export default function GoogleCompletePage() {
  const { status, signIn } = useAuth();
  const navigate = useNavigate();
  const finishReaffiliation = useReaffiliationFinish();
  const requested = useRef(false);
  // 이어서 할 수 없을 때의 안내: { message, link }
  const [failure, setFailure] = useState(null);
  // 가입이나 재소속을 이어서 할 때 필요한 값: { purpose, signupToken, registrationType, consents, profile, message }
  const [signup, setSignup] = useState(null);

  useEffect(() => {
    // 처음 열 때 하는 토큰 갱신이 끝난 뒤에 교환해야, 늦게 끝난 갱신이 새 로그인 상태를 덮어쓰지 않는다.
    // 결과는 한 번만 꺼낼 수 있으므로 교환 요청도 한 번만 보낸다.
    if (status === "loading" || requested.current) {
      return;
    }
    requested.current = true;

    async function finishSignup(result) {
      const { signupToken, consents, profile } = result;
      try {
        if (result.purpose === "REAFFILIATION") {
          const { accountProofToken } = result;
          finishReaffiliation(
            await reaffiliate({ signupToken, accountProofToken, profile }),
          );
          return;
        }
        const { googleProofToken } = result;
        await registerWithGoogle({
          signupToken,
          googleProofToken,
          consents,
          profile,
        });
        navigate("/login", { replace: true, state: { signupCompleted: true } });
      } catch (error) {
        const code = getErrorCode(error);
        const message = getErrorMessage(error);
        if (code === "AUTH_REQUIRED") {
          setFailure(toSignupFailure(result.registrationType, message));
        } else if (code === "VALIDATION_FAILED" && profile) {
          setFailure({ message: PROFILE_REJECTED_MESSAGE });
        } else {
          setSignup({ ...result, message });
        }
      }
    }

    async function finish() {
      let result;
      try {
        result = await exchangeGoogleResult();
      } catch (error) {
        setFailure({
          message: getErrorMessage(error),
          link: status === "authenticated" ? MY_PAGE_LINK : LOGIN_LINK,
        });
        return;
      }
      if (result.status === "AUTHENTICATED") {
        signIn(result.login);
        navigate(getHomePath(result.login.role), { replace: true });
      } else if (result.status === "LINKED") {
        navigate("/my-page", { replace: true, state: { googleLinked: true } });
      } else if (
        result.status === "SIGNUP_VERIFIED" ||
        result.status === "REAFFILIATION_VERIFIED"
      ) {
        await finishSignup(result);
      } else if (
        result.purpose === "SIGNUP" ||
        result.purpose === "REAFFILIATION"
      ) {
        setSignup({ ...result, message: UNFINISHED_MESSAGES[result.status] });
      } else {
        setFailure({
          message: UNFINISHED_MESSAGES[result.status],
          link: result.purpose === "LINK" ? MY_PAGE_LINK : LOGIN_LINK,
        });
      }
    }

    finish();
  }, [status, signIn, navigate, finishReaffiliation]);

  if (failure) {
    return (
      <AuthLayout title="Google 인증">
        <EmptyState
          title={failure.message}
          action={
            failure.link && (
              <NextLink to={failure.link.to}>{failure.link.label}</NextLink>
            )
          }
        />
      </AuthLayout>
    );
  }

  if (signup) {
    return (
      <AuthLayout
        title="회원가입"
        description="새 계정을 만들거나 쓰던 계정을 연결해 주세요."
      >
        <JoinStep
          initialExisting={signup.purpose === "REAFFILIATION"}
          signupToken={signup.signupToken}
          profile={signup.profile ?? undefined}
          initialConsents={signup.consents ?? undefined}
          initialErrorMessage={signup.message}
          onCompleted={() =>
            navigate("/login", {
              replace: true,
              state: { signupCompleted: true },
            })
          }
          onExpired={(message) =>
            setFailure(toSignupFailure(signup.registrationType, message))
          }
          onProfileRejected={() =>
            setFailure({ message: PROFILE_REJECTED_MESSAGE })
          }
        />
      </AuthLayout>
    );
  }

  return (
    <AuthLayout title="Google 인증">
      <p>
        <Spinner label={null} /> Google 인증 결과를 확인하고 있습니다.
      </p>
    </AuthLayout>
  );
}

// 최초 인사 담당자는 초대 메일로만 다시 시작할 수 있어 이동할 링크가 없다.
function toSignupFailure(registrationType, message) {
  if (registrationType === "FIRST_COMPANY_ADMIN") {
    return { message: `${message} 초대 메일에 있는 링크를 다시 눌러 주세요.` };
  }
  return { message, link: SIGNUP_LINK };
}
