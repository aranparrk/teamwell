import { useState } from "react";
import { verifyAffiliation } from "../../../api/authApi";
import { getErrorMessage, getFieldErrors } from "../../../api/errorMessage";
import Alert from "../../../components/feedback/Alert";
import Button from "../../../components/form/Button";
import FormField from "../../../components/form/FormField";
import Input from "../../../components/form/Input";
import SignupForm from "./SignupForm";

/**
 * 가입 1단계: 기업코드와 사번으로 소속을 확인한다(AUTH-03-01, API-AUTH-009).
 * @param {{ notice: string, onVerified: (affiliation: object) => void }} props notice는 인증이 만료돼 되돌아왔을 때의 안내
 */
export default function AffiliationStep({ notice, onVerified }) {
  const [companyCode, setCompanyCode] = useState("");
  const [employeeNo, setEmployeeNo] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState(notice);
  const [fieldErrors, setFieldErrors] = useState({});

  async function handleSubmit(event) {
    event.preventDefault();
    if (submitting) {
      return;
    }
    setSubmitting(true);
    setErrorMessage("");
    setFieldErrors({});
    try {
      onVerified(await verifyAffiliation({ companyCode, employeeNo }));
    } catch (error) {
      // 틀려도 입력한 값은 지우지 않는다. 어느 값이 틀렸는지는 서버도 알려 주지 않는다(AUTH-03 예외).
      setFieldErrors(getFieldErrors(error));
      setErrorMessage(getErrorMessage(error));
      setSubmitting(false);
    }
  }

  return (
    <SignupForm onSubmit={handleSubmit} noValidate>
      <FormField
        id="signup-company-code"
        label="기업코드"
        helperText="회사 인사 담당자에게 받은 코드예요. 예: TW-12AB-34CD"
        error={fieldErrors.companyCode}
      >
        <Input
          autoComplete="off"
          value={companyCode}
          onChange={(event) => setCompanyCode(event.target.value)}
          required
        />
      </FormField>
      <FormField
        id="signup-employee-no"
        label="사번"
        error={fieldErrors.employeeNo}
      >
        <Input
          autoComplete="off"
          value={employeeNo}
          onChange={(event) => setEmployeeNo(event.target.value)}
          required
        />
      </FormField>
      {errorMessage && <Alert tone="error">{errorMessage}</Alert>}
      <Button type="submit" loading={submitting} fullWidth>
        소속 확인
      </Button>
    </SignupForm>
  );
}
