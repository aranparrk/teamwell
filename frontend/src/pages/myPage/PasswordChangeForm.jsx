import { useState } from "react";
import styled from "styled-components";
import { changePassword } from "../../api/authApi";
import {
  getErrorCode,
  getErrorMessage,
  getFieldErrors,
} from "../../api/errorMessage";
import Alert from "../../components/feedback/Alert";
import Button from "../../components/form/Button";
import FormField from "../../components/form/FormField";
import PasswordInput from "../../components/form/PasswordInput";

const PASSWORD_MIN_LENGTH = 15;
const EMPTY_VALUES = {
  currentPassword: "",
  newPassword: "",
  passwordConfirmation: "",
};

const Form = styled.form`
  display: grid;
  gap: var(--space-lg);
`;

// 서버에 보내기 전에 칸마다 확인한다. 같은 검사를 서버도 다시 한다.
function validate({ currentPassword, newPassword, passwordConfirmation }) {
  const errors = {};
  if (currentPassword === "") {
    errors.currentPassword = "현재 비밀번호를 입력해 주세요.";
  }
  if (newPassword.length < PASSWORD_MIN_LENGTH) {
    errors.newPassword = `비밀번호를 ${PASSWORD_MIN_LENGTH}자 이상 입력해 주세요.`;
  } else if (newPassword === currentPassword) {
    errors.newPassword = "현재 비밀번호와 다른 비밀번호를 입력해 주세요.";
  }
  if (newPassword !== passwordConfirmation) {
    errors.passwordConfirmation = "비밀번호가 일치하지 않습니다.";
  }
  return errors;
}

/**
 * 로그인 상태 비밀번호 변경(API-AUTH-020). 바꾼 뒤에도 이 화면의 로그인은 유지된다.
 */
export default function PasswordChangeForm() {
  const [values, setValues] = useState(EMPTY_VALUES);
  const [fieldErrors, setFieldErrors] = useState({});
  const [errorMessage, setErrorMessage] = useState("");
  const [completed, setCompleted] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  function handleChange(event) {
    const { name, value } = event.target;
    setValues((prev) => ({ ...prev, [name]: value }));
    setCompleted(false);
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (submitting) {
      return;
    }
    setErrorMessage("");
    setCompleted(false);
    const inputErrors = validate(values);
    setFieldErrors(inputErrors);
    if (Object.keys(inputErrors).length > 0) {
      return;
    }
    setSubmitting(true);
    try {
      await changePassword(values);
      setValues(EMPTY_VALUES);
      setCompleted(true);
    } catch (error) {
      if (getErrorCode(error) === "INVALID_CREDENTIALS") {
        setFieldErrors({ currentPassword: getErrorMessage(error) });
        return;
      }
      setFieldErrors(getFieldErrors(error));
      setErrorMessage(getErrorMessage(error));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Form onSubmit={handleSubmit} noValidate>
      <FormField
        id="password-change-current"
        label="현재 비밀번호"
        error={fieldErrors.currentPassword}
      >
        <PasswordInput
          name="currentPassword"
          autoComplete="current-password"
          value={values.currentPassword}
          onChange={handleChange}
          required
        />
      </FormField>
      <FormField
        id="password-change-new"
        label="새 비밀번호"
        helperText={`${PASSWORD_MIN_LENGTH}자 이상 입력해 주세요.`}
        error={fieldErrors.newPassword}
      >
        <PasswordInput
          name="newPassword"
          autoComplete="new-password"
          value={values.newPassword}
          onChange={handleChange}
          required
        />
      </FormField>
      <FormField
        id="password-change-confirmation"
        label="새 비밀번호 확인"
        error={fieldErrors.passwordConfirmation}
      >
        <PasswordInput
          name="passwordConfirmation"
          autoComplete="new-password"
          value={values.passwordConfirmation}
          onChange={handleChange}
          required
        />
      </FormField>
      {errorMessage && <Alert tone="error">{errorMessage}</Alert>}
      {completed && (
        <Alert tone="success">
          비밀번호를 변경했어요. 다른 기기에서는 다시 로그인해야 해요.
        </Alert>
      )}
      <Button type="submit" loading={submitting}>
        비밀번호 변경
      </Button>
    </Form>
  );
}
