import { CircleCheck, CircleX, Info, TriangleAlert } from "lucide-react";

const statusIcons = {
  success: CircleCheck,
  warning: TriangleAlert,
  error: CircleX,
  info: Info,
};

export function getStatusTone(tone, fallback) {
  const normalized = tone === "danger" ? "error" : tone;
  return Object.hasOwn(statusIcons, normalized) ? normalized : fallback;
}

export function getStatusIcon(tone) {
  return statusIcons[tone];
}
