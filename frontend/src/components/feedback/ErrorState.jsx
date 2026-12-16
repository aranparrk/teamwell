import { CircleX } from "lucide-react";
import Button from "../form/Button";
import EmptyState from "./EmptyState";

export default function ErrorState({
  title = "데이터를 불러오지 못했어요.",
  description,
  onRetry,
  retryLabel = "다시 시도",
}) {
  return (
    <EmptyState
      icon={CircleX}
      title={title}
      description={description}
      action={
        onRetry && (
          <Button variant="secondary" onClick={onRetry}>
            {retryLabel}
          </Button>
        )
      }
    />
  );
}
