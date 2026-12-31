/**
 * 남은 초를 분:초로 바꾼다. 125 → "2:05"
 * @param {number} seconds
 * @returns {string}
 */
export default function formatSeconds(seconds) {
  return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, "0")}`;
}
