import { useState } from "react";
import { CircleAlert, Clock, Mail } from "lucide-react";
import styled from "styled-components";
import { getErrorCode, getErrorMessage } from "../../api/errorMessage";
import { resendInvitation } from "../../api/opsCompanyApi";
import Icon from "../../components/Icon";
import Card from "../../components/display/Card";
import Tooltip from "../../components/display/Tooltip";
import Button from "../../components/form/Button";

const INVITATION_ACTIONS = {
  NOT_SENT: { label: "미발송", icon: Mail, action: "초대 보내기" },
  FAILED: { label: "발송 실패", icon: CircleAlert, action: "다시 보내기" },
  EXPIRED: { label: "링크 만료", icon: Clock, action: "다시 보내기" },
};

const List = styled.ul`
  display: grid;
  gap: var(--space-sm);
  margin: 0;
  padding: 0;
  list-style: none;

  li {
    display: flex;
    align-items: center;
    gap: var(--space-sm);
    min-width: 0;
  }
`;

const StatusMark = styled.span`
  display: inline-flex;
  color: var(--color-warning-text);
`;

const Name = styled.span`
  flex: 1;
  min-width: 0;
  color: var(--color-text-strong);
  overflow-wrap: anywhere;
`;

const Note = styled.p`
  margin-block-start: var(--space-md);
  color: var(--color-text-muted);
`;

/**
 * 초대 확인 필요 기업과 발송 버튼(OPS-01-02, API-OPS-004).
 * @param {{ companies: { items: object[], totalCount: number }, onSent: (toast: { tone: string, message: string }) => void }} props
 */
export default function InviteRequiredCard({ companies, onSent }) {
  const [sendingId, setSendingId] = useState(null);
  const { items, totalCount } = companies;

  async function handleSend(companyId) {
    setSendingId(companyId);
    try {
      await resendInvitation(companyId);
      onSent({ tone: "success", message: "초대 메일이 발송되었습니다." });
    } catch (error) {
      // 3분 대기처럼 메일을 보내기 전에 막힌 경우는 서버가 준 이유를 그대로 알린다.
      onSent({
        tone: "error",
        message:
          getErrorCode(error) === "SERVICE_UNAVAILABLE"
            ? "초대 메일을 발송하지 못했습니다."
            : getErrorMessage(error),
      });
    } finally {
      setSendingId(null);
    }
  }

  return (
    <Card title="초대 확인 필요">
      {items.length === 0 ? (
        <p>초대를 확인할 기업이 없습니다.</p>
      ) : (
        <List role="list">
          {items.map(({ companyId, companyName, invitationStatus }) => {
            const { label, icon, action } =
              INVITATION_ACTIONS[invitationStatus];
            return (
              <li key={companyId}>
                <Tooltip content={label} align="start">
                  <StatusMark role="img" aria-label={label} tabIndex={0}>
                    <Icon icon={icon} size="md" />
                  </StatusMark>
                </Tooltip>
                <Name>{companyName}</Name>
                <Button
                  size="sm"
                  variant="outline"
                  aria-label={`${companyName} ${action}`}
                  onClick={() => handleSend(companyId)}
                  loading={sendingId === companyId}
                  disabled={sendingId !== null}
                >
                  {action}
                </Button>
              </li>
            );
          })}
        </List>
      )}
      {totalCount > items.length && (
        <Note>
          전체 {totalCount}개 중 최근 등록한 {items.length}개입니다. 나머지는
          기업 목록에서 확인할 수 있습니다.
        </Note>
      )}
    </Card>
  );
}
