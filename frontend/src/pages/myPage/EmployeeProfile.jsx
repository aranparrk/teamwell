import { useEffect, useState } from "react";
import styled from "styled-components";
import { getErrorMessage } from "../../api/errorMessage";
import { getMyProfile } from "../../api/myProfileApi";
import ErrorState from "../../components/feedback/ErrorState";
import Skeleton from "../../components/feedback/Skeleton";

const GENDER_LABELS = { MALE: "남성", FEMALE: "여성" };

const Container = styled.div`
  display: grid;
  gap: var(--space-lg);
`;

const List = styled.dl`
  display: grid;
  gap: var(--space-lg);
  margin: 0;
`;

const Row = styled.div`
  display: grid;
  grid-template-columns: 7em minmax(0, 1fr);
  gap: var(--space-md);

  dt {
    color: var(--color-text-muted);
  }

  dd {
    margin: 0;
    overflow-wrap: anywhere;
  }
`;

const Hint = styled.p`
  color: var(--color-text-muted);
  font-size: var(--font-size-caption);
  line-height: var(--line-height-caption);
`;

/**
 * 인사 담당자가 관리하는 내 명부 정보(API-EMP-015). 보기만 할 수 있다.
 * 내 정보와 따로 불러와, 여기가 실패해도 마이페이지의 다른 카드는 그대로 쓸 수 있다.
 */
export default function EmployeeProfile() {
  const [profile, setProfile] = useState(null);
  const [errorMessage, setErrorMessage] = useState("");
  // 다시 시도를 누르면 숫자가 바뀌어 명부 정보를 다시 불러온다.
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let ignore = false;
    getMyProfile()
      .then((data) => {
        if (!ignore) {
          setProfile(data);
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

  if (errorMessage) {
    return (
      <ErrorState
        title="명부 정보를 불러오지 못했어요."
        description={errorMessage}
        onRetry={handleRetry}
      />
    );
  }
  if (!profile) {
    return <Skeleton height="var(--layout-chart-height)" />;
  }

  const rows = [
    ["사번", profile.employeeNo],
    ["부서", profile.department],
    ["직급", profile.jobTitle],
    ["사내 이메일", profile.workEmail],
    ["입사일", profile.joinedOn],
    ["생년월일", profile.birthDate],
    ["성별", GENDER_LABELS[profile.gender]],
  ];
  return (
    <Container>
      <List>
        {rows.map(([label, value]) => (
          <Row key={label}>
            <dt>{label}</dt>
            <dd>{value || "등록되지 않음"}</dd>
          </Row>
        ))}
      </List>
      <Hint>
        명부 정보가 실제와 다르면 인사 담당자에게 수정을 요청해 주세요.
      </Hint>
    </Container>
  );
}
