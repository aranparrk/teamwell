import { useState } from "react";
import styled from "styled-components";
import {
  getErrorCode,
  getErrorMessage,
  getFieldErrors,
} from "../../api/errorMessage";
import Alert from "../../components/feedback/Alert";
import FormField from "../../components/form/FormField";
import PasswordInput from "../../components/form/PasswordInput";
import GoogleButton from "../auth/google/GoogleButton";
import useGoogleStart from "../auth/google/useGoogleStart";

const Form = styled.form`
  display: grid;
  gap: var(--space-lg);
`;

/**
 * Google 계정 연결(API-AUTH-002~004). 먼저 버튼만 보이고, 누르면 현재 비밀번호를 확인한 뒤 Google로 보낸다.
 * @param {{ linked: boolean, justLinked: boolean }} props justLinked는 방금 연결하고 돌아왔을 때 true
 */
export default function GoogleLinkForm({ linked, justLinked }) {
  const { starting, startGoogle } = useGoogleStart();
  const [opened, setOpened] = useState(false);
  const [currentPassword, setCurrentPassword] = useState("");
  const [passwordError, setPasswordError] = useState("");
  const [errorMessage, setErrorMessage] = useState("");

  if (linked) {
    return justLinked ? (
      <Alert tone="success">
        Google 계정을 연결했어요. 이제 Google로도 로그인할 수 있어요.
      </Alert>
    ) : (
      <p>연결됨 · Google로 로그인할 수 있어요.</p>
    );
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (starting) {
      return;
    }
    setErrorMessage("");
    if (currentPassword === "") {
      setPasswordError("현재 비밀번호를 입력해 주세요.");
      return;
    }
    setPasswordError("");
    try {
      await startGoogle({ purpose: "LINK", currentPassword });
    } catch (error) {
      if (getErrorCode(error) === "INVALID_CREDENTIALS") {
        setPasswordError(getErrorMessage(error));
        return;
      }
      setPasswordError(getFieldErrors(error).currentPassword ?? "");
      setErrorMessage(getErrorMessage(error));
    }
  }

  return (
    <Form onSubmit={handleSubmit} noValidate>
      <p>연결하면 비밀번호 대신 Google로도 로그인할 수 있어요.</p>
      {opened && (
        <FormField
          id="google-link-password"
          label="현재 비밀번호"
          helperText="본인인지 확인한 뒤 Google 화면으로 이동해요."
          error={passwordError}
        >
          <PasswordInput
            autoComplete="current-password"
            value={currentPassword}
            onChange={(event) => setCurrentPassword(event.target.value)}
            required
          />
        </FormField>
      )}
      {errorMessage && <Alert tone="error">{errorMessage}</Alert>}
      {opened ? (
        <GoogleButton key="submit" type="submit" loading={starting}>
          확인하고 Google로 이동
        </GoogleButton>
      ) : (
        // key가 다르면 다른 버튼으로 그려져, 여는 클릭이 바로 제출되지 않는다.
        <GoogleButton key="open" onClick={() => setOpened(true)}>
          Google 계정 연결
        </GoogleButton>
      )}
    </Form>
  );
}
