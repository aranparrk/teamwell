import { useState } from "react";
import Button from "../../../components/form/Button";
import ReaffiliationStep from "../reaffiliation/ReaffiliationStep";
import AccountStep from "./AccountStep";

/**
 * 가입 마지막 단계. 새 계정을 만들지(AccountStep), 이전 회사에서 쓰던 계정을 연결할지(ReaffiliationStep) 고른다.
 * initialErrorMessage는 처음 보여 주는 쪽에만 띄운다.
 * @param {{ initialExisting?: boolean, initialConsents?: Array<{ termCode: string, termVersion: string }>, initialErrorMessage?: string, onCompleted: () => void }} props 나머지 props는 두 화면에 그대로 넘긴다
 */
export default function JoinStep({
  initialExisting = false,
  initialConsents,
  initialErrorMessage = "",
  onCompleted,
  ...stepProps
}) {
  const [existing, setExisting] = useState(initialExisting);
  const [firstMessage, setFirstMessage] = useState(initialErrorMessage);

  function toggle() {
    setFirstMessage("");
    setExisting((prev) => !prev);
  }

  return (
    <>
      {existing ? (
        <ReaffiliationStep {...stepProps} initialErrorMessage={firstMessage} />
      ) : (
        <AccountStep
          {...stepProps}
          initialConsents={initialConsents}
          initialErrorMessage={firstMessage}
          onCompleted={onCompleted}
        />
      )}
      <Button variant="ghost" onClick={toggle} fullWidth>
        {existing ? "새 계정 만들기" : "이전 회사에서 쓰던 계정 연결하기"}
      </Button>
    </>
  );
}
