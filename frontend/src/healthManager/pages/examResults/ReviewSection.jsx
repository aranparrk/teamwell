import { Badge } from "../../components/Badges";
import { Body, Muted, Row, SectionTitle, Stack } from "../../components/ui";
import {
  REVIEW_ACTIONS,
  REVIEW_STATUSES,
  formatSubmittedAt,
} from "./examResultLabels";

/** 결과지 확인 상태와 승인·반려 이력을 보여 줘요. 승인·반려 버튼은 다른 이슈에서 붙여요. */
export default function ReviewSection({ detail }) {
  const { reviewStatus, reviews, rejectionNotice } = detail;
  const { label, tone } = REVIEW_STATUSES[reviewStatus];
  const lastRejection = reviews.findLast(({ action }) => action === "REJECTED");

  return (
    <Stack $gap="sm">
      <Row>
        <SectionTitle>결과지 확인</SectionTitle>
        <Badge tone={tone}>{label}</Badge>
        {!detail.latest && <Badge tone="neutral">다시 제출 전의 결과지</Badge>}
      </Row>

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
                {review.reason && ` · ${review.reason}`}
              </Muted>
            </li>
          ))}
        </ul>
      )}
    </Stack>
  );
}
