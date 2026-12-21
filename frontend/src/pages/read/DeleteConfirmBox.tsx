import { useEffect, useRef } from 'react'
import type { KeyboardEvent } from 'react'
import { useFetcher } from 'react-router'
import type { ReadActionResult } from './readData'

interface DeleteConfirmBoxProps {
  onCancel: () => void
}

/** 글 삭제 확인 상자(시안 read.html delete-confirm-box). 브라우저 기본 confirm 대신 본문 위에 펼친다. 성공하면 action이 목록으로 보낸다. */
export function DeleteConfirmBox({ onCancel }: DeleteConfirmBoxProps) {
  const fetcher = useFetcher<ReadActionResult>()
  const cancelRef = useRef<HTMLButtonElement>(null)
  const deleting = fetcher.state !== 'idle'

  // 열릴 때 안전한 쪽인 `취소`에 포커스를 둔다(시안과 같다)
  useEffect(() => {
    cancelRef.current?.focus()
  }, [])

  // 요청 중에는 Esc로 닫지 않는다
  function handleKeyDown(event: KeyboardEvent<HTMLElement>) {
    if (event.key === 'Escape' && !deleting) onCancel()
  }

  return (
    <section
      className="delete-confirm-box"
      role="alertdialog"
      aria-labelledby="delete-confirm-title"
      aria-describedby="delete-confirm-desc"
      onKeyDown={handleKeyDown}
    >
      <h2 id="delete-confirm-title" className="delete-confirm-title">이 글을 삭제할까요?</h2>
      <p id="delete-confirm-desc" className="delete-confirm-desc">
        삭제하면 목록과 검색에서 즉시 사라지며, 대기 중인 수집·요약 작업은 취소됩니다.
      </p>
      {fetcher.data?.message && <p className="form-error" role="alert">{fetcher.data.message}</p>}
      <fetcher.Form method="post" className="delete-confirm-actions">
        <input type="hidden" name="intent" value="delete" />
        <button type="submit" className="btn btn-danger-solid" disabled={deleting}>{deleting ? '삭제 중...' : '삭제하기'}</button>
        <button ref={cancelRef} type="button" className="btn" disabled={deleting} onClick={onCancel}>취소</button>
      </fetcher.Form>
    </section>
  )
}
