import { useEffect, useRef, useState } from 'react'
import type { ClipboardEvent, FormEvent } from 'react'
import { useFetcher } from 'react-router'
import {
  FORMAT_NOTE_HTML,
  FORMAT_NOTE_TEXT,
  buildManualRequest,
  decidePastedHtml,
  validateManualText,
} from '../../lib/manualContent'
import type { ReadActionResult } from './readData'

interface ManualContentBoxProps {
  hasContent: boolean // 이미 본문이 있는 글이면 하루 저장 한도를 쓴다는 안내를 보인다
  onClose: () => void
}

/** 본문 직접 넣기 입력 상자(시안 read.html manual-content-box). 붙여넣은 서식(HTML)은 이 컴포넌트 상태에만 두고 화면에는 넣지 않는다. */
export function ManualContentBox({ hasContent, onClose }: ManualContentBoxProps) {
  const fetcher = useFetcher<ReadActionResult>()
  const textRef = useRef<HTMLTextAreaElement>(null)
  const [pastedHtml, setPastedHtml] = useState<string | null>(null)
  const [clientError, setClientError] = useState<string | null>(null)
  const saving = fetcher.state !== 'idle'
  const errorMessage = clientError ?? fetcher.data?.message ?? null

  // 열릴 때 본문 칸에 포커스를 둔다(브라우저 기능)
  useEffect(() => {
    textRef.current?.focus()
  }, [])

  // 성공하면 상자를 닫는다. 새 본문은 action 뒤 loader가 다시 불러 화면에 그린다
  useEffect(() => {
    if (fetcher.data?.manualSaved) onClose()
  }, [fetcher.data, onClose])

  // Esc로 닫는다(요청 중에는 닫지 않는다)
  useEffect(() => {
    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape' && !saving) onClose()
    }
    document.addEventListener('keydown', handleKeyDown)
    return () => document.removeEventListener('keydown', handleKeyDown)
  }, [saving, onClose])

  /** 1. 빈 칸에 붙여넣을 때만 서식을 보관한다. 입력 칸에는 브라우저가 텍스트만 넣는다 */
  function handlePaste(event: ClipboardEvent<HTMLTextAreaElement>) {
    const target = event.currentTarget
    const kept = decidePastedHtml({
      value: target.value,
      selectionStart: target.selectionStart,
      selectionEnd: target.selectionEnd,
      html: event.clipboardData.getData('text/html'),
    })
    setPastedHtml(kept)
    setClientError(null)
  }

  /** 2. 붙여넣은 뒤 한 글자라도 고치면 서식을 버린다(고친 내용이 무시되지 않게) */
  function handleInput(event: FormEvent<HTMLTextAreaElement>) {
    // 붙여넣기로 생긴 입력은 방금 보관한 서식을 지우지 않는다.
    // 플래그로 "다음 입력 한 번"을 건너뛰면, 서식만 있고 글자가 없는 클립보드처럼 입력 이벤트가 오지 않을 때
    // 플래그가 남아 사용자가 직접 친 첫 글자가 무시되므로 입력 종류로 판단한다
    if ((event.nativeEvent as InputEvent).inputType === 'insertFromPaste') return
    setPastedHtml(null)
    setClientError(null)
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const text = String(form.get('text') ?? '')
    const problem = validateManualText(text)
    setClientError(problem)
    if (problem) {
      textRef.current?.focus()
      return
    }
    const request = buildManualRequest(text, pastedHtml, String(form.get('title') ?? ''))
    // html은 상태에서만 꺼내 보내고 입력 칸이나 화면에는 넣지 않는다
    const payload = new FormData()
    payload.set('intent', 'manualContent')
    payload.set('text', request.text)
    if (request.html) payload.set('html', request.html)
    if (request.title) payload.set('title', request.title)
    fetcher.submit(payload, { method: 'post' })
  }

  return (
    <section id="manual-content-box" className="notice" aria-labelledby="manual-content-title">
      <div className="notice-head">
        <strong id="manual-content-title">본문 직접 넣기</strong>
      </div>
      <p>원문 페이지에서 본문을 복사해 붙여넣으세요. 소제목·목록·코드 같은 서식은 함께 저장하고 이미지는 빠집니다.</p>
      {hasContent && <p>이미 본문이 있는 글이라 다시 넣으면 오늘 저장 한도 1개를 씁니다.</p>}
      <form noValidate onSubmit={handleSubmit} style={{ marginTop: 'var(--space-3)' }}>
        <div className="form-field">
          <label className="form-label" htmlFor="manual-title-input">제목 (선택)</label>
          <input
            id="manual-title-input"
            name="title"
            className="form-input"
            type="text"
            maxLength={500}
            placeholder="비워 두면 지금 제목을 유지합니다"
            disabled={saving}
          />
        </div>
        <div className="form-field">
          <label className="form-label" htmlFor="manual-content-input">본문</label>
          <textarea
            id="manual-content-input"
            name="text"
            ref={textRef}
            className="form-input"
            rows={12}
            disabled={saving}
            aria-invalid={errorMessage ? true : undefined}
            aria-describedby={`manual-content-help${errorMessage ? ' manual-content-error' : ''}`}
            onPaste={handlePaste}
            onInput={handleInput}
          />
          <p id="manual-content-help" className="form-help">빈 줄로 문단을 나눕니다. 200,000자를 넘으면 앞부분만 저장합니다.</p>
          <p className="form-help" aria-live="polite">{pastedHtml ? FORMAT_NOTE_HTML : FORMAT_NOTE_TEXT}</p>
          {errorMessage && <p id="manual-content-error" className="form-error" role="alert">{errorMessage}</p>}
        </div>
        <p className="form-help">저장한 글과 직접 넣은 본문은 본인만 볼 수 있으며, 그 내용에 대한 책임은 저장한 본인에게 있습니다.</p>
        <div className="notice-actions">
          <button type="submit" className="btn btn-primary" disabled={saving}>{saving ? '저장 중...' : '저장'}</button>
          <button type="button" className="btn" disabled={saving} onClick={onClose}>취소</button>
        </div>
      </form>
    </section>
  )
}
