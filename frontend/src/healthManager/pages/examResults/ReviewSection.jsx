import { Badge, OwnRecordBadge } from "../../components/Badges";
import { Body, Muted, Row, SectionTitle, Stack } from "../../components/ui";
import {
  REVIEW_ACTIONS,
  REVIEW_STATUSES,
  formatSubmittedAt,
} from "./examResultLabels";
import ReviewActions from "./ReviewActions";

/** 결과지 확인 상태, 승인·반려·승인 취소 버튼, 처리 이력을 보여 줘요. */
export default function ReviewSection({ detail, onReviewed }) {
  const { reviewStatus, reviews, rejectionNotice } = detail;
  const { label, tone } = REVIEW_STATUSES[reviewStatus];
  const lastRejection = reviews.findLast(({ action }) => action === "REJECTED");

  return (
    <Stack $gap="sm">
      <Row>
        <SectionTitle>결과지 확인</SectionTitle>
        <Badge tone={tone}>{label}</Badge>
        {!detail.latest && <Badge tone="neutral">다시 제출 전의 결과지</Badge>}
        {detail.ownRecord && <OwnRecordBadge />}
      </Row>

      <ReviewActions detail={detail} onReviewed={onReviewed} />

      {reviewStatus === "REJECTED" && lastRejection?.reason && (
        <Body>반려 사유: {lastRejection.reason}</Body>
      )}
      {rejectionNotice && (
        <Muted>
          반려 알림{" "}
          {rejectionNotice.deliveryStatus === "FAILED" ? "발송 실패" : "발송"}
        </Muted>
      )}

      {reviews.length === 0 ? (
        <Muted>아직 승인·반려 기록이 없어요.</Muted>
      ) : (
        <ul aria-label="검수 이력">
          {reviews.map((review) => (
            <li key={review.reviewId}>
              <Muted>
                {formatSubmittedAt(review.reviewedAt)} ·{" "}
                {REVIEW_ACTIONS[review.action]}
                {review.reviewerName && ` · ${review.reviewerName}`}
                {review.selfHandled && " · 본인 처리"}
                {review.reason && ` · ${review.reason}`}
                {review.examInfoManuallyEntered && " · 검진일·판정 직접 입력"}
              </Muted>
            </li>
          ))}
        </ul>
      )}
    </Stack>
  );
}
