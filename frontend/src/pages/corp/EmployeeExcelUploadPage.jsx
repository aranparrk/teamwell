import { useState } from "react";
import styled from "styled-components";
import { useNavigate } from "react-router";

import {
  downloadEmployeeExcelTemplate,
  registerEmployeesFromExcel,
  validateEmployeeExcel,
} from "../../api/employeeApi";
import { getErrorMessage } from "../../api/errorMessage";
import Alert from "../../components/feedback/Alert";
import Card from "../../components/display/Card";
import Button from "../../components/form/Button";
import FileUpload from "../../components/form/FileUpload";
import PageHeader from "../../components/layout/PageHeader";
import { usePageBreadcrumbs } from "../../routes/usePageBreadcrumbs";

const PageStack = styled.div`
  display: grid;
  gap: var(--space-lg);
`;

const Actions = styled.div`
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-sm);
`;

const RowList = styled.ul`
  display: grid;
  gap: var(--space-sm);
  padding-inline-start: var(--space-lg);
`;

const Summary = styled.dl`
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(8rem, 1fr));
  gap: var(--space-md);
  margin: 0 0 var(--space-lg);

  div {
    padding: var(--space-md);
    border: 1px solid var(--color-line);
    border-radius: var(--radius-md);
  }

  dt {
    color: var(--color-text-muted);
  }

  dd {
    margin: var(--space-xs) 0 0;
    font-size: var(--font-size-heading-sm);
    font-weight: var(--font-weight-bold);
  }
`;

export default function EmployeeExcelUploadPage() {
  const navigate = useNavigate();
  const breadcrumbs = usePageBreadcrumbs("임직원 엑셀 일괄 등록", [
    { label: "임직원 관리" },
  ]);
  const [file, setFile] = useState(null);
  const [validation, setValidation] = useState(null);
  const [registration, setRegistration] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  async function downloadTemplate() {
    setError(null);
    try {
      const blob = await downloadEmployeeExcelTemplate();
      const url = window.URL.createObjectURL(blob);
      const anchor = document.createElement("a");
      anchor.href = url;
      anchor.download = "teamwell-employee-template.xlsx";
      anchor.click();
      window.URL.revokeObjectURL(url);
    } catch (requestError) {
      setError(getErrorMessage(requestError));
    }
  }

  async function validateFile() {
    if (!file) return;
    setLoading(true);
    setError(null);
    setRegistration(null);
    try {
      setValidation(await validateEmployeeExcel(file));
    } catch (requestError) {
      setValidation(null);
      setError(getErrorMessage(requestError));
    } finally {
      setLoading(false);
    }
  }

  async function registerFile() {
    if (!file || !validation?.validCount) return;
    setLoading(true);
    setError(null);
    try {
      setRegistration(await registerEmployeesFromExcel(file));
    } catch (requestError) {
      setError(getErrorMessage(requestError));
    } finally {
      setLoading(false);
    }
  }

  return (
    <PageStack>
      <PageHeader
        title="임직원 엑셀 일괄 등록"
        description="엑셀 명단을 검증하고 오류 행을 제외한 정상 행만 등록합니다."
        breadcrumbs={breadcrumbs}
        actions={
          <Button variant="outline" onClick={() => navigate("/corp/employees")}>
            명단 관리
          </Button>
        }
      />
      {error && <Alert tone="danger">{error}</Alert>}
      {registration && (
        <>
          <Alert tone="success">
            임직원 {registration.registeredCount}명을 등록했습니다. 오류 행{" "}
            {registration.errorCount}건은 등록하지 않았습니다.
          </Alert>
          {registration.errorRows?.length > 0 && (
            <Card title="등록 중 확인된 오류">
              <RowList aria-label="등록 오류 행 목록">
                {registration.errorRows.map((row) => (
                  <li key={row.rowNumber}>
                    {row.rowNumber}행
                    {row.employeeNo ? ` (${row.employeeNo})` : ""}:{" "}
                    {row.errors
                      .map(
                        (fieldError) =>
                          `${fieldError.field} - ${fieldError.reason}`,
                      )
                      .join("; ")}
                  </li>
                ))}
              </RowList>
            </Card>
          )}
        </>
      )}
      <Card title="파일 업로드 및 검증">
        <Actions>
          <Button variant="outline" onClick={downloadTemplate}>
            엑셀 양식 다운로드
          </Button>
        </Actions>
        <FileUpload
          accept=".xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
          aria-label="임직원 엑셀 파일"
          onChange={(event) => {
            setFile(event.target.files?.[0] ?? null);
            setValidation(null);
            setRegistration(null);
            setError(null);
          }}
        />
        <Actions>
          <Button
            disabled={!file || loading}
            loading={loading}
            onClick={validateFile}
          >
            등록 전 검증
          </Button>
          <Button
            variant="primary"
            disabled={
              !validation?.validCount || Boolean(registration) || loading
            }
            loading={loading}
            onClick={registerFile}
          >
            정상 행 등록
          </Button>
        </Actions>
      </Card>
      {validation && (
        <Card title="검증 결과">
          <Summary>
            <div>
              <dt>전체 행</dt>
              <dd>{validation.totalRows}</dd>
            </div>
            <div>
              <dt>정상 행</dt>
              <dd>{validation.validCount}</dd>
            </div>
            <div>
              <dt>오류 행</dt>
              <dd>{validation.errorCount}</dd>
            </div>
          </Summary>
          {validation.validRows.length > 0 && (
            <>
              <h3>등록할 정상 행</h3>
              <RowList aria-label="정상 행 목록">
                {validation.validRows.map((row) => (
                  <li key={row.rowNumber}>
                    {row.rowNumber}행: {row.name} ({row.employeeNo})
                  </li>
                ))}
              </RowList>
            </>
          )}
          {validation.errorRows.length > 0 ? (
            <RowList aria-label="오류 행 목록">
              {validation.errorRows.map((row) => (
                <li key={row.rowNumber}>
                  {row.rowNumber}행
                  {row.employeeNo ? ` (${row.employeeNo})` : ""}:{" "}
                  {row.errors
                    .map(
                      (fieldError) =>
                        `${fieldError.field} - ${fieldError.reason}`,
                    )
                    .join("; ")}
                </li>
              ))}
            </RowList>
          ) : (
            <p>오류가 없습니다. 정상 행을 등록할 수 있습니다.</p>
          )}
        </Card>
      )}
    </PageStack>
  );
}
