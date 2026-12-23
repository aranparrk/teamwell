import { useEffect, useState } from "react";

function getRemainingSeconds(target) {
  if (!target) {
    return 0;
  }
  return Math.max(0, Math.ceil((Date.parse(target) - Date.now()) / 1000));
}

/**
 * 목표 시각까지 남은 초를 1초마다 다시 계산한다. 화면을 오래 가려 뒀다 돌아와도 실제 시각 기준이라 어긋나지 않는다.
 * @param {string | null} target ISO 시각. null이면 0
 * @returns {number} 남은 초(0 이상)
 */
export default function useCountdown(target) {
  const [, setTick] = useState(0);
  const remaining = getRemainingSeconds(target);
  const running = remaining > 0;

  useEffect(() => {
    if (!running) {
      return undefined;
    }
    const timer = setInterval(() => setTick((prev) => prev + 1), 1000);
    return () => clearInterval(timer);
  }, [running, target]);

  return remaining;
}
