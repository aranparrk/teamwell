import { getErrorMessage } from "../../../api/errorMessage";
import Alert from "../../../components/feedback/Alert";
import ErrorState from "../../../components/feedback/ErrorState";
import Spinner from "../../../components/feedback/Spinner";
import Button from "../../../components/form/Button";
import {
  Badge,
  FollowUpStatus,
  OwnRecordBadge,
  SelfHandledBadge,
} from "../../components/Badges";
import SidePanel from "../../components/SidePanel";
import {
  Body,
  Card,
  Muted,
  Row,
  SectionTitle,
  Stack,
} from "../../components/ui";
import { formatSubmittedAt } from "../examResults/examResultLabels";
import {
  canResendGuidance,
  canRetryGuidance,
  getRetryBlockedReason,
} from "./guidanceLabels";

function GuidanceDetail({ detail, onRetry, onResend }) {
  const sent = detail.deliveries.some(
    ({ deliveryStatus }) => deliveryStatus === "SENT",
  );
  const item = {
    deliveryStatus: sent ? "SENT" : "FAILED",
    caseStatus: detail.caseStatus,
    draftId: detail.draftId,
  };
  const blocked = detail.selfHandlingBlocked;
  const blockedReason = blocked
    ? "다른 보건 담당자가 있어 본인 건의 안내는 다시 보낼 수 없어요."
    : getRetryBlockedReason(item);

  return (
    <Stack $gap="section">
      <Alert>
        이 창을 열면 근거 결과지의 열람 기록이 남아요. 보건 담당자가 열어도
        직원의 &quot;확인 완료&quot;는 바뀌지 않아요.
      </Alert>

      <Card>
        <Row $justify="space-between">
          <SectionTitle>{detail.employeeName}</SectionTitle>
          <Row>
            {detail.ownRecord && <OwnRecordBadge />}
            {detail.selfHandled && <SelfHandledBadge />}
            <FollowUpStatus status={detail.caseStatus} />
          </Row>
        </Row>
        <Muted>보낸 사람 {detail.createdByName ?? "-"}</Muted>
        <Muted>
          직원이 처음 연 시각{" "}
          {detail.readAt
            ? formatSubmittedAt(detail.readAt)
            : "아직 열지 않았어요"}
        </Muted>
      </Card>

      <Stack $gap="sm">
        <SectionTitle>{detail.title}</SectionTitle>
        <Body>{detail.body}</Body>
      </Stack>

      <Stack $gap="sm">
        <SectionTitle>발송 시도</SectionTitle>
        <Stack $gap="sm" as="ol">
          {detail.deliveries.map((delivery, index) => (
            <li key={index}>
              <Row>
                {delivery.deliveryStatus === "SENT" ? (
                  <Badge tone="success">발송 성공</Badge>
                ) : (
                  <Badge tone="danger">발송 실패</Badge>
                )}
                <span>{formatSubmittedAt(delivery.attemptedAt)}</span>
              </Row>
              {delivery.failureReason && (
                <Muted>실패 이유: {delivery.failureReason}</Muted>
              )}
            </li>
          ))}
        </Stack>
      </Stack>

      {!sent && (
        <Stack $gap="sm">
          {blockedReason && <Muted>{blockedReason}</Muted>}
          <Row>
            <Button
              disabled={blocked || !canRetryGuidance(item)}
              onClick={() =>
                onRetry({
                  notificationId: detail.notificationId,
                  employeeName: detail.employeeName,
                  caseStatus: detail.caseStatus,
                })
              }
            >
              다시 보내기
            </Button>
          </Row>
        </Stack>
      )}

      {sent && (
        <Stack $gap="sm">
          {blocked && <Muted>{blockedReason}</Muted>}
          {detail.caseStatus !== "IN_PROGRESS" && (
            <Muted>
              완료되었거나 지정이 취소된 사후관리 건이라 재안내할 수 없어요.
            </Muted>
          )}
          <Row>
            <Button
              disabled={blocked || !canResendGuidance(item)}
              onClick={() => onResend(detail.draftId)}
            >
              재안내하기
            </Button>
          </Row>
        </Stack>
      )}
    </Stack>
  );
}

/**
 * 안내 발송 상세 창. state는 { status: "loading" | "ready" | "error", data, error }.
 * 상세는 서버가 열람 기록을 남기므로, 창을 열 때 한 번만 불러온다(부르는 쪽은 클릭 처리에서 호출).
 */
export default function GuidancePanel({
  state,
  onRetryLoad,
  onClose,
  onRetry,
  onResend,
}) {
  return (
    <SidePanel
      title="안내 발송 상세"
      description="실제로 보낸 안내와 발송 시도 결과예요."
      onClose={onClose}
    >
      {state.status === "loading" && (
        <Spinner label="안내 상세를 불러오고 있어요." />
      )}
      {state.status === "error" && (
        <ErrorState
          title="안내 상세를 불러오지 못했어요."
          description={getErrorMessage(state.error)}
          onRetry={onRetryLoad}
        />
      )}
      {state.status === "ready" && (
        <GuidanceDetail
          detail={state.data}
          onRetry={onRetry}
          onResend={onResend}
        />
      )}
    </SidePanel>
  );
}
