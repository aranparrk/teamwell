/** 서버의 UTC 시각을 한국 시각 "YYYY-MM-DD HH:mm"으로 바꾼다. */
export default function formatDateTime(isoString) {
  // sv-SE 형식이 "YYYY-MM-DD HH:mm"이다.
  return new Date(isoString).toLocaleString("sv-SE", {
    timeZone: "Asia/Seoul",
    dateStyle: "short",
    timeStyle: "short",
  });
}
