import { useState } from "react";
import styled from "styled-components";
import {
  getErrorCode,
  getErrorMessage,
  getFieldErrors,
} from "../../api/errorMessage";
import { updateCompany } from "../../api/opsCompanyApi";
import Alert from "../../components/feedback/Alert";
import FormField from "../../components/form/FormField";
import { formatBusinessNumber } from "../../components/ops/formatBusinessNumber";

const FIELDS = [
  { name: "companyName", label: "기업명", maxLength: 200 },
  { name: "businessNumber", label: "사업자등록번호", beforeSignupOnly: true },
  {
    name: "firstAdminName",
    label: "담당자 이름",
    maxLength: 100,
    beforeSignupOnly: true,
  },
  {
    name: "firstAdminEmail",
    label: "담당자 이메일",
    type: "email",
    maxLength: 254,
    beforeSignupOnly: true,
    helperText:
      "이메일을 바꾸면 기존 초대 링크는 취소됩니다. 저장한 뒤 초대 보내기를 눌러 주세요.",
  },
  {
    name: "firstAdminEmployeeNo",
    label: "담당자 사원번호",
    maxLength: 50,
    beforeSignupOnly: true,
  },
];

const Form = styled.form`
  display: grid;
  gap: var(--space-lg);
`;

function toValues(company) {
  return {
    companyName: company.companyName,
    businessNumber: formatBusinessNumber(company.businessNumber),
    firstAdminName: company.firstAdmin?.name ?? "",
    firstAdminEmail: company.firstAdmin?.email ?? "",
    firstAdminEmployeeNo: company.firstAdmin?.employeeNo ?? "",
  };
}

/**
 * 기업 정보 수정 폼(API-OPS-009). 바뀐 항목만 보낸다. 최초 담당자가 가입하면 기업명만 고칠 수 있다.
 * 저장 버튼은 부르는 쪽의 창에 있어서 id로 연결한다. 입력값 검사는 서버가 하고 칸별 문구를 그대로 보여 준다.
 */
export default function CompanyEditForm({
  id,
  company,
  onSavingChange,
  onSaved,
  onError,
}) {
  const joined = company.signupStatus === "COMPLETED";
  const [initialValues] = useState(() => toValues(company));
  const [values, setValues] = useState(initialValues);
  const [errors, setErrors] = useState({});
  const [requestError, setRequestError] = useState("");

  function changeField({ target: { name, value } }) {
    setValues((current) => ({
      ...current,
      [name]: name === "businessNumber" ? formatBusinessNumber(value) : value,
    }));
    setErrors((current) => ({ ...current, [name]: undefined }));
    setRequestError("");
  }

  async function handleSubmit(event) {
    event.preventDefault();
    const changes = Object.fromEntries(
      Object.entries(values)
        .map(([name, value]) => [name, value.trim()])
        .filter(([name, value]) => value !== initialValues[name]),
    );
    if (Object.keys(changes).length === 0) {
      setRequestError("변경된 항목이 없습니다.");
      return;
    }

    onSavingChange(true);
    setErrors({});
    setRequestError("");
    try {
      onSaved(await updateCompany(company.companyId, changes));
    } catch (error) {
      if (getErrorCode(error) === "DUPLICATE_RESOURCE") {
        setErrors({ businessNumber: getErrorMessage(error) });
      } else {
        setErrors(getFieldErrors(error));
        setRequestError(getErrorMessage(error));
      }
      onError(error);
    } finally {
      onSavingChange(false);
    }
  }

  return (
    <Form id={id} onSubmit={handleSubmit} noValidate>
      {joined && (
        <Alert>최초 담당자가 가입을 완료해 기업명만 수정할 수 있습니다.</Alert>
      )}
      {requestError && <Alert tone="error">{requestError}</Alert>}
      {FIELDS.map(({ beforeSignupOnly, helperText, ...field }) => {
        const locked = joined && beforeSignupOnly;
        return (
          <FormField
            key={field.name}
            {...field}
            value={values[field.name]}
            onChange={changeField}
            error={errors[field.name]}
            helperText={locked ? undefined : helperText}
            disabled={locked}
            required
          />
        );
      })}
    </Form>
  );
}
