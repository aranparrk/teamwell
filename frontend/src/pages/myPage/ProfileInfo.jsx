import styled from "styled-components";
import { ROLE_LABELS } from "../../auth/roles";
import formatPhoneNumber from "./formatPhoneNumber";

const List = styled.dl`
  display: grid;
  gap: var(--space-lg);
  margin: 0;
`;

const Row = styled.div`
  display: grid;
  grid-template-columns: 7em minmax(0, 1fr);
  gap: var(--space-md);

  dt {
    color: var(--color-text-muted);
  }

  dd {
    margin: 0;
    overflow-wrap: anywhere;
  }
`;

const Hint = styled.p`
  color: var(--color-text-muted);
  font-size: var(--font-size-caption);
  line-height: var(--line-height-caption);
`;

/**
 * 내 정보 보기. 명부 값(이름·기업·휴대전화)은 여기서 바꿀 수 없다. 운영자는 명부가 없어 이메일과 역할만 나온다.
 * @param {{ me: { email: string, role: string, employeeId: number | null, name: string | null, companyName: string | null, phoneNumber: string | null } }} props
 */
export default function ProfileInfo({ me }) {
  return (
    <List>
      <Row>
        <dt>이메일</dt>
        <dd>{me.email}</dd>
      </Row>
      <Row>
        <dt>역할</dt>
        <dd>{ROLE_LABELS[me.role]}</dd>
      </Row>
      {me.employeeId !== null && (
        <>
          <Row>
            <dt>이름</dt>
            <dd>{me.name}</dd>
          </Row>
          <Row>
            <dt>소속 기업</dt>
            <dd>{me.companyName}</dd>
          </Row>
          <Row>
            <dt>휴대전화</dt>
            <dd>
              {me.phoneNumber
                ? formatPhoneNumber(me.phoneNumber)
                : "등록되지 않음"}
              <Hint>변경은 인사 담당자에게 요청해 주세요.</Hint>
            </dd>
          </Row>
        </>
      )}
    </List>
  );
}
