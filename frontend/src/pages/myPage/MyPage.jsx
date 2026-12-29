import { useEffect, useState } from "react";
import { useLocation } from "react-router";
import styled from "styled-components";
import { getMe } from "../../api/authApi";
import { getErrorMessage } from "../../api/errorMessage";
import Card from "../../components/display/Card";
import ErrorState from "../../components/feedback/ErrorState";
import Skeleton from "../../components/feedback/Skeleton";
import PageHeader from "../../components/layout/PageHeader";
import { usePageBreadcrumbs } from "../../routes/usePageBreadcrumbs";
import EmployeeProfile from "./EmployeeProfile";
import GoogleLinkForm from "./GoogleLinkForm";
import PasswordChangeForm from "./PasswordChangeForm";
import ProfileInfo from "./ProfileInfo";
import TermConsentList from "./TermConsentList";

// 경로와 제목은 다른 화면처럼 왼쪽에 두고 카드만 가운데에 둔다.
const Sections = styled.div`
  display: grid;
  gap: var(--space-xl);
  max-width: var(--layout-dialog-wide);
  margin: 0 auto;
`;

/**
 * 마이페이지(AUTH-04, /my-page). 네 역할이 함께 쓴다.
 */
export default function MyPage() {
  const title = "마이페이지";
  const location = useLocation();
  const breadcrumbs = usePageBreadcrumbs(title);
  const [me, setMe] = useState(null);
  const [errorMessage, setErrorMessage] = useState("");
  // 다시 시도를 누르면 숫자가 바뀌어 내 정보를 다시 불러온다.
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let ignore = false;
    getMe()
      .then((data) => {
        if (!ignore) {
          setMe(data);
        }
      })
      .catch((error) => {
        if (!ignore) {
          setErrorMessage(getErrorMessage(error));
        }
      });
    return () => {
      ignore = true;
    };
  }, [attempt]);

  function handleRetry() {
    setErrorMessage("");
    setAttempt((prev) => prev + 1);
  }

  return (
    <>
      <PageHeader title={title} breadcrumbs={breadcrumbs} />
      <Sections>
        {errorMessage && (
          <Card>
            <ErrorState
              title="내 정보를 불러오지 못했어요."
              description={errorMessage}
              onRetry={handleRetry}
            />
          </Card>
        )}
        {!me && !errorMessage && (
          <Skeleton height="var(--layout-chart-height)" />
        )}
        {me && (
          <>
            <Card title="내 정보">
              <ProfileInfo me={me} />
            </Card>
            {/* 운영자는 명부가 없다. */}
            {me.employeeId !== null && (
              <Card title="명부 정보">
                <EmployeeProfile />
              </Card>
            )}
            <Card title="Google 계정 연결">
              <GoogleLinkForm
                linked={me.googleLinked}
                justLinked={location.state?.googleLinked === true}
              />
            </Card>
            {/* Google 전용 계정은 바꿀 비밀번호가 없어 메뉴를 숨긴다. */}
            {me.passwordConfigured && (
              <Card title="비밀번호 변경">
                <PasswordChangeForm />
              </Card>
            )}
            <Card title="약관 동의 내역">
              {/* 재동의 창에서 동의하면 key가 바뀌어 내역을 다시 불러온다. */}
              <TermConsentList key={location.key} />
            </Card>
          </>
        )}
      </Sections>
    </>
  );
}
