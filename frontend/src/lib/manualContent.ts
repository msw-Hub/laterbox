// 본문 직접 넣기(Task 111)에서 붙여넣은 서식(HTML)을 보관·폐기하고 보낼 값을 고르는 순수 함수들이다.

export const MAX_MANUAL_LENGTH = 1_000_000 // 본문·서식 한 칸의 글자 수 상한(API.md 22번)

export const MANUAL_TEXT_EMPTY_MESSAGE = '본문을 입력해 주세요.'
export const MANUAL_TEXT_TOO_LONG_MESSAGE = '본문이 너무 깁니다. 1,000,000자 이하로 넣어 주세요.'

export const FORMAT_NOTE_HTML = '서식을 포함해 저장합니다.'
export const FORMAT_NOTE_TEXT = '일반 텍스트로 저장합니다.'

interface PasteInput {
  value: string // 붙여넣기 직전 입력 칸의 내용
  selectionStart: number
  selectionEnd: number
  html: string // 클립보드의 text/html(없으면 빈 문자열)
}

/** 붙여넣은 서식을 보관할지 정한다. 빈 칸(또는 전체 선택)에 붙여넣고 HTML이 비어 있지 않으며 상한 이하일 때만 HTML을, 아니면 null을 돌려준다. */
export function decidePastedHtml({ value, selectionStart, selectionEnd, html }: PasteInput): string | null {
  const replacesAll = value === '' || (selectionStart === 0 && selectionEnd === value.length)
  if (!replacesAll || html.trim() === '' || html.length > MAX_MANUAL_LENGTH) return null
  return html
}

/** 본문 글자를 검사한다. 문제가 없으면 null, 있으면 입력 칸 아래에 보일 문구를 돌려준다. */
export function validateManualText(text: string): string | null {
  if (text.trim() === '') return MANUAL_TEXT_EMPTY_MESSAGE
  if (text.length > MAX_MANUAL_LENGTH) return MANUAL_TEXT_TOO_LONG_MESSAGE
  return null
}

/** 서버 요청 본문을 만든다. 서식은 보관돼 있을 때만, 제목은 공백이 아닐 때만 넣는다. */
export function buildManualRequest(text: string, pastedHtml: string | null, title: string) {
  return {
    text,
    ...(pastedHtml ? { html: pastedHtml } : {}),
    ...(title.trim() ? { title: title.trim() } : {}),
  }
}
