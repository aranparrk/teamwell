import { useEffect, useState } from "react";
import styled from "styled-components";
import { getMyCompany } from "../../api/companyApi";
import Card from "../../components/display/Card";
import Alert from "../../components/feedback/Alert";
import ErrorState from "../../components/feedback/ErrorState";
import Skeleton from "../../components/feedback/Skeleton";
import PageHeader from "../../components/layout/PageHeader";
import { usePageBreadcrumbs } from "../../routes/usePageBreadcrumbs";

const Code = styled.p`
  margin: var(--space-md) 0;
  color: var(--color-text-strong);
  font-family: var(--font-family-number);
  font-size: var(--font-size-heading);
  font-weight: var(--font-weight-semibold);
  overflow-wrap: anywhere;
`;

export default function CompanyCodePage() {
  const breadcrumbs = usePageBreadcrumbs("기업 코드", [{ label: "기업 관리" }]);
  const [state, setState] = useState({
    status: "loading",
    company: null,
    message: "",
  });
  const [retry, setRetry] = useState(0);

  useEffect(() => {
    let active = true;
    getMyCompany()
      .then(
        (company) =>
          active && setState({ status: "success", company, message: "" }),
      )
      .catch(
        (error) =>
          active &&
          setState({
            status: "error",
            company: null,
            message:
              error.response?.data?.error?.message ??
              "기업 코드를 불러오지 못했습니다.",
          }),
      );
    return () => {
      active = false;
    };
  }, [retry]);

  return (
    <>
      <PageHeader
        title="기업 코드"
        description="임직원이 가입할 때 사용할 회사 코드를 확인하세요."
        breadcrumbs={breadcrumbs}
      />
      {state.status === "loading" && <Skeleton height="10rem" />}
      {state.status === "error" && (
        <Card>
          <ErrorState
            title="기업 정보를 불러오지 못했습니다."
            description={state.message}
            onRetry={() => setRetry((value) => value + 1)}
          />
        </Card>
      )}
      {state.status === "success" && (
        <Card title={state.company.companyName ?? "회사 정보"}>
          {state.company.companyCode ? (
            <Code aria-label="기업 코드">{state.company.companyCode}</Code>
          ) : (
            <Alert>아직 발급된 기업 코드가 없습니다.</Alert>
          )}
          <p>
            이 코드를 임직원에게 전달하면 가입 과정에서 회사에 연결할 수
            있습니다.
          </p>
        </Card>
      )}
    </>
  );
}
