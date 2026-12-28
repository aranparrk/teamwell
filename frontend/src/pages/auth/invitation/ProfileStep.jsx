import { useState } from "react";
import styled from "styled-components";
import Button from "../../../components/form/Button";
import DatePicker from "../../../components/form/DatePicker";
import FormField from "../../../components/form/FormField";
import Input from "../../../components/form/Input";
import Select from "../../../components/form/Select";
import SignupForm from "../signup/SignupForm";

const PHONE_PATTERN = /^01[0-9]-?[0-9]{3,4}-?[0-9]{4}$/;

const GENDER_OPTIONS = [
  { value: "FEMALE", label: "여성" },
  { value: "MALE", label: "남성" },
];

// 화면에 보이는 순서. name은 서버가 주는 missingFields의 이름과 같다.
const PROFILE_FIELDS = [
  {
    name: "phoneNumber",
    label: "휴대전화 번호",
    helperText: "비밀번호를 잊었을 때 이 번호로 본인을 확인해요.",
    render: (inputProps) => (
      <Input type="tel" autoComplete="tel" maxLength={13} {...inputProps} />
    ),
  },
  {
    name: "birthDate",
    label: "생년월일",
    render: (inputProps) => <DatePicker autoComplete="bday" {...inputProps} />,
  },
  {
    name: "gender",
    label: "성별",
    render: (inputProps) => (
      <Select
        options={GENDER_OPTIONS}
        placeholder="선택해 주세요"
        {...inputProps}
      />
    ),
  },
  {
    name: "department",
    label: "부서",
    render: (inputProps) => <Input maxLength={100} {...inputProps} />,
  },
  {
    name: "jobTitle",
    label: "직급",
    render: (inputProps) => <Input maxLength={100} {...inputProps} />,
  },
  {
    name: "workEmail",
    label: "사내메일",
    helperText: "로그인 이메일과 달라도 돼요.",
    render: (inputProps) => (
      <Input type="email" maxLength={254} {...inputProps} />
    ),
  },
  {
    name: "joinedOn",
    label: "입사일",
    render: (inputProps) => <DatePicker {...inputProps} />,
  },
];

const Summary = styled.dl`
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  gap: var(--space-xs) var(--space-lg);
  padding: var(--space-lg);
  border-radius: var(--radius-sm);
  background: var(--color-bg);
`;

const Term = styled.dt`
  color: var(--color-text-muted);
`;

const Detail = styled.dd`
  overflow-wrap: anywhere;
`;

function validate(fields, profile) {
  const errors = {};
  for (const { name, label } of fields) {
    if (!profile[name]?.trim()) {
      errors[name] = `${label} 칸을 채워 주세요.`;
    }
  }
  if (!errors.phoneNumber && profile.phoneNumber !== undefined) {
    if (!PHONE_PATTERN.test(profile.phoneNumber.trim())) {
      errors.phoneNumber = "휴대전화 번호를 확인해 주세요.";
    }
  }
  return errors;
}

/**
 * 초대 가입 1단계: 초대 정보를 확인하고, 명부에서 비어 있는 칸만 입력한다(AUTH-02-02).
 * @param {{ invitation: object, initialProfile: Record<string, string>, initialErrors: Record<string, string>, expired: boolean, onSubmitted: (profile: Record<string, string>) => void }} props
 */
export default function ProfileStep({
  invitation,
  initialProfile,
  initialErrors,
  expired,
  onSubmitted,
}) {
  const [profile, setProfile] = useState(initialProfile);
  const [fieldErrors, setFieldErrors] = useState(initialErrors);
  const fields = PROFILE_FIELDS.filter(({ name }) =>
    invitation.missingFields.includes(name),
  );

  function handleChange(name, value) {
    setProfile((prev) => ({ ...prev, [name]: value }));
    // 다시 입력하기 시작한 칸의 오류 문구는 지운다.
    setFieldErrors((prev) => ({ ...prev, [name]: undefined }));
  }

  function handleSubmit(event) {
    event.preventDefault();
    if (expired) {
      return;
    }
    const errors = validate(fields, profile);
    setFieldErrors(errors);
    if (Object.keys(errors).length > 0) {
      return;
    }
    onSubmitted(
      Object.fromEntries(
        fields.map(({ name }) => [name, profile[name].trim()]),
      ),
    );
  }

  return (
    <SignupForm onSubmit={handleSubmit} noValidate>
      <Summary aria-label="초대 정보">
        <Term>기업</Term>
        <Detail>{invitation.companyName}</Detail>
        <Term>이름</Term>
        <Detail>{invitation.name}</Detail>
        <Term>사번</Term>
        <Detail>{invitation.employeeNo}</Detail>
        <Term>초대 이메일</Term>
        <Detail>{invitation.invitedEmailMasked}</Detail>
      </Summary>
      {fields.map(({ name, label, helperText, render }) => (
        <FormField
          key={name}
          id={`invitation-${name}`}
          label={label}
          helperText={helperText}
          error={fieldErrors[name]}
          required
        >
          {render({
            value: profile[name] ?? "",
            onChange: (event) => handleChange(name, event.target.value),
          })}
        </FormField>
      ))}
      <Button type="submit" disabled={expired} fullWidth>
        다음
      </Button>
    </SignupForm>
  );
}
