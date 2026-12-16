/** ISO-8601 시각(예: 2026-12-12T10:00:00+09:00)에서 화면에 보일 날짜(YYYY-MM-DD)만 꺼낸다. 서버가 한국 시간대로 내려 주므로 자르기만 한다. */
export function formatDate(iso: string): string {
  return iso.slice(0, 10)
}
