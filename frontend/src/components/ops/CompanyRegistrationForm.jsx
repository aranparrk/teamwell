import { useRef, useState } from "react";
import styled from "styled-components";
import { Check } from "lucide-react";
import {
  getErrorCode,
  getErrorMessage,
  getFieldErrors,
} from "../../api/errorMessage";
import Button from "../form/Button";
import FormField from "../form/FormField";

const Layout = styled.div`
  display: grid;
  grid-template-columns: minmax(13rem, 20rem) minmax(0, 1fr);
  gap: var(--space-lg);
  align-items: start;
  @media (max-width: 56rem) {
    grid-template-columns: 1fr;
  }
`;

const Steps = styled.ol`
  display: grid;
  gap: var(--space-xl);
  list-style: none;
  margin: 0;
  padding: var(--space-xl);
  border: 1px solid var(--color-panel-line);
  border-radius: var(--radius-card);
  background: var(--color-surface);
`;

const Step = styled.li`
  display: grid;
  grid-template-columns: 2.5rem 1fr;
  gap: var(--space-md);
  align-items: center;
  color: ${({ $active, $done }) => ($active || $done ? "var(--color-brand)" : "var(--color-text-muted)")};
`;

const StepNumber = styled.span`
  display: grid;
  place-items: center;
  width: 2.5rem;
  height: 2.5rem;
  border-radius: 50%;
  color: ${({ $active, $done }) => ($active || $done ? "var(--color-on-brand)" : "var(--color-text-muted)")};
  background: ${({ $active, $done }) => ($active || $done ? "var(--color-brand)" : "var(--color-bg)")};
  font-weight: var(--font-weight-semibold);
`;

const StepTitle = styled.strong`
  display: block;
  color: var(--color-text-strong);
`;

const StepDescription = styled.span`
  display: block;
  margin-top: var(--space-xs);
  color: var(--color-text-muted);
  font-size: var(--font-size-caption);
`;

const Panel = styled.section`
  min-width: 0;
  padding: var(--space-xl);
  border: 1px solid var(--color-panel-line);
  border-radius: var(--radius-card);
  background: var(--color-surface);
  box-shadow: var(--shadow-card);
`;

const PanelTitle = styled.h2`
  margin: 0 0 var(--space-lg);
  color: var(--color-text-strong);
  font-size: var(--font-size-subtitle);
  font-weight: var(--font-weight-regular);
`;

const Form = styled.form`
  display: grid;
  gap: var(--space-lg);
`;

const Fields = styled.div`
  display: grid;
  gap: var(--space-lg);
`;

const Actions = styled.div`
  display: flex;
  justify-content: flex-end;
  gap: var(--space-sm);
  padding-top: var(--space-lg);
  border-top: 1px solid var(--color-line);
`;

const Details = styled.dl`
  display: grid;
  gap: var(--space-sm);
  margin: 0;
`;

const DetailGroup = styled.div`
  display: grid;
  grid-template-columns: minmax(7rem, 10rem) minmax(0, 1fr);
  gap: var(--space-sm) var(--space-md);
  padding: var(--space-lg);
  border-radius: var(--radius-md);
  background: var(--color-bg);
  & dt {
    color: var(--color-text-muted);
  }
  & dd {
    margin: 0;
    color: var(--color-text-strong);
    overflow-wrap: anywhere;
  }
  @media (max-width: 38rem) {
    grid-template-columns: 1fr;
    gap: var(--space-xs);
  }
`;

const Notice = styled.p`
  margin: 0;
  color: var(--color-error-text);
  font-size: var(--font-size-caption);
`;

const EMPTY_COMPANY = {
  companyName: "",
  businessNumber: "",
  firstAdminName: "",
  firstAdminEmail: "",
  firstAdminEmployeeNo: "",
};

const FIELDS = [
  ["companyName", "기업명", "기업명을 입력해 주세요."],
  ["firstAdminName", "담당자 이름", "담당자 이름을 입력해 주세요."],
  ["firstAdminEmail", "담당자 이메일", "담당자 이메일을 입력해 주세요."],
  [
    "firstAdminEmployeeNo",
    "담당자 사원번호",
    "담당자 사원번호를 입력해 주세요.",
  ],
];

function formatBusinessNumber(value) {
  const digits = value.replace(/\D/g, "").slice(0, 10);
  return [digits.slice(0, 3), digits.slice(3, 5), digits.slice(5)]
    .filter(Boolean)
    .join("-");
}

function validateCompany(values) {
  const errors = {};
  for (const [name, , message] of FIELDS) {
    if (!values[name].trim()) errors[name] = message;
  }
  if (!values.businessNumber.trim())
    errors.businessNumber = "사업자등록번호를 입력해 주세요.";
  else if (!/^\d{10}$/.test(values.businessNumber.replace(/-/g, ""))) {
    errors.businessNumber = "사업자등록번호 10자리를 입력해 주세요.";
  }
  if (
    values.firstAdminEmail &&
    !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(values.firstAdminEmail.trim())
  ) {
    errors.firstAdminEmail = "이메일 형식을 확인해 주세요.";
  }
  return errors;
}

/**
 * 기업 등록 입력 폼(OPS-02). 1단계 입력과 중복 확인, 2단계 확인과 초대 발송을 맡는다.
 * onCheck·onConfirm이 던진 오류를 받아 보여 주므로, 부르는 쪽에서 오류를 삼키지 않는다.
 * @param {{ onCheck: (body: object) => Promise<unknown>, onConfirm: (body: object) => Promise<unknown>, onCancel: () => void }} props
 */
export default function CompanyRegistrationForm({
  onCheck,
  onConfirm,
  onCancel,
}) {
  const [values, setValues] = useState(EMPTY_COMPANY);
  const [errors, setErrors] = useState({});
  const [step, setStep] = useState(1);
  const [submitting, setSubmitting] = useState(false);
  const [requestError, setRequestError] = useState("");
  const submitInFlight = useRef(false);

  function changeField(event) {
    const { name, value } = event.target;
    setValues((previous) => ({
      ...previous,
      [name]: name === "businessNumber" ? formatBusinessNumber(value) : value,
    }));
    setErrors((previous) => ({ ...previous, [name]: undefined }));
    setRequestError("");
  }

  function getRequest() {
    return {
      ...Object.fromEntries(
        Object.entries(values).map(([name, value]) => [name, value.trim()]),
      ),
      businessNumber: values.businessNumber.replace(/-/g, ""),
    };
  }

  async function submit(event) {
    event.preventDefault();
    if (submitInFlight.current) return;
    setRequestError("");
    if (step === 1) {
      const nextErrors = validateCompany(values);
      setErrors(nextErrors);
      if (Object.keys(nextErrors).length) return;
    }
    submitInFlight.current = true;
    setSubmitting(true);
    try {
      if (step === 1) {
        await onCheck(getRequest());
        setStep(2);
      } else {
        await onConfirm(getRequest());
      }
    } catch (error) {
      const errorCode = getErrorCode(error);
      if (errorCode === "DUPLICATE_RESOURCE") {
        // 확인 단계 사이에 다른 요청이 먼저 등록했을 수도 있다. 입력값은 그대로 두고 번호만 고치게 한다.
        setStep(1);
        setErrors({ businessNumber: getErrorMessage(error) });
      } else {
        const fieldErrors = getFieldErrors(error);
        if (Object.keys(fieldErrors).length > 0) setStep(1);
        setErrors(fieldErrors);
        setRequestError(getErrorMessage(error));
      }
    } finally {
      submitInFlight.current = false;
      setSubmitting(false);
    }
  }

  const stepLabels = [
    ["기업 정보 작성", "필수 정보를 입력합니다"],
    ["최초 담당자 확인", "입력한 정보를 확인합니다"],
  ];

  return (
    <Layout>
      <Steps aria-label="기업 등록 단계">
        {stepLabels.map(([title, description], index) => {
          const number = index + 1;
          return (
            <Step
              key={title}
              $active={step === number}
              $done={step > number}
              aria-current={step === number ? "step" : undefined}
            >
              <StepNumber $active={step === number} $done={step > number}>
                {step > number ? <Check size={18} /> : number}
              </StepNumber>
              <span>
                <StepTitle>{title}</StepTitle>
                <StepDescription>{description}</StepDescription>
              </span>
            </Step>
          );
        })}
      </Steps>
      <Panel>
        <PanelTitle>
          {step === 1 ? "기업 정보 작성" : "최초 담당자 확인"}
        </PanelTitle>
        <Form onSubmit={submit} noValidate>
          {step === 1 ? (
            <Fields>
              <FormField
                label="기업명"
                name="companyName"
                placeholder="기업명을 입력해 주세요."
                value={values.companyName}
                onChange={changeField}
                error={errors.companyName}
                required
              />
              <FormField
                label="사업자등록번호"
                name="businessNumber"
                placeholder="사업자등록번호를 입력해 주세요."
                value={values.businessNumber}
                onChange={changeField}
                error={errors.businessNumber}
                required
              />
              {FIELDS.slice(1).map(([name, label, placeholder]) => (
                <FormField
                  key={name}
                  label={label}
                  name={name}
                  type={name === "firstAdminEmail" ? "email" : "text"}
                  placeholder={placeholder}
                  value={values[name]}
                  onChange={changeField}
                  error={errors[name]}
                  required
                />
              ))}
            </Fields>
          ) : (
            <Details>
              <DetailGroup>
                <dt>기업명</dt>
                <dd>{values.companyName}</dd>
                <dt>사업자등록번호</dt>
                <dd>{values.businessNumber}</dd>
              </DetailGroup>
              <DetailGroup>
                <dt>담당자 이름</dt>
                <dd>{values.firstAdminName}</dd>
                <dt>담당자 이메일</dt>
                <dd>{values.firstAdminEmail}</dd>
                <dt>사원번호</dt>
                <dd>{values.firstAdminEmployeeNo}</dd>
              </DetailGroup>
            </Details>
          )}
          {requestError && <Notice role="alert">{requestError}</Notice>}
          <Actions>
            {step === 1 ? (
              <>
                <Button type="button" variant="secondary" onClick={onCancel}>
                  취소
                </Button>
                <Button type="submit" loading={submitting}>
                  다음
                </Button>
              </>
            ) : (
              <>
                <Button
                  type="button"
                  variant="secondary"
                  onClick={() => {
                    setStep(1);
                    setRequestError("");
                  }}
                  disabled={submitting}
                >
                  이전
                </Button>
                <Button type="submit" loading={submitting}>
                  초대 링크 보내기
                </Button>
              </>
            )}
          </Actions>
        </Form>
      </Panel>
    </Layout>
  );
}
