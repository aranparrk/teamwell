import { useNavigate } from "react-router";
import styled from "styled-components";
import { registerCompany, validateCompany } from "../../api/opsCompanyApi";
import PageHeader from "../../components/layout/PageHeader";
import CompanyRegistrationForm from "../../components/ops/CompanyRegistrationForm";
import { usePageBreadcrumbs } from "../../routes/usePageBreadcrumbs";

const Stack = styled.div`
  display: grid;
  gap: var(--space-lg);
`;
const RequiredHint = styled.span`
  padding: var(--space-xs) var(--space-md);
  border-radius: var(--radius-full);
  color: var(--color-info-text);
  background: var(--color-info-bg);
  font-size: var(--font-size-caption);
  font-weight: var(--font-weight-semibold);
`;

export default function CompanyRegistrationPage() {
  const navigate = useNavigate();
  const title = "기업 등록";
  const breadcrumbs = usePageBreadcrumbs(title, [{ label: "기업 관리" }]);

  async function confirmCompany(body) {
    const { companyId, companyName, invitationStatus } =
      await registerCompany(body);
    // 메일 발송에 실패해도 기업은 등록됐으므로 똑같이 기업 관리로 간다(OPS-02 v0.3).
    navigate("/ops/companies", {
      state: {
        registered: {
          companyId,
          companyName,
          invitationFailed: invitationStatus === "FAILED",
        },
      },
    });
  }

  return (
    <>
      <PageHeader
        title={title}
        breadcrumbs={breadcrumbs}
        actions={<RequiredHint>필수 정보 입력</RequiredHint>}
      />
      <Stack>
        <CompanyRegistrationForm
          onCheck={validateCompany}
          onConfirm={confirmCompany}
          onCancel={() => navigate("/ops/companies")}
        />
      </Stack>
    </>
  );
}
