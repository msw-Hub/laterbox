import { useEffect, useRef } from 'react'

interface SaveDialogProps {
  open: boolean
  onClose: () => void
}

/** 목록 위에 뜨는 글 저장 창의 틀(시안 list.html의 dialog). 저장 동작과 접수·중복·오류 안내는 Task 080에서 붙인다. */
export function SaveDialog({ open, onClose }: SaveDialogProps) {
  const dialogRef = useRef<HTMLDialogElement>(null)

  // 브라우저 기능(<dialog>.showModal)을 쓰므로 effect를 쓴다. 닫으면 열었던 버튼으로 포커스가 돌아간다
  useEffect(() => {
    const dialog = dialogRef.current
    if (!dialog) return
    if (open && !dialog.open) dialog.showModal()
    if (!open && dialog.open) dialog.close()
  }, [open])

  return (
    <dialog ref={dialogRef} className="save-dialog" aria-labelledby="save-dialog-title" onClose={onClose}>
      <div className="save-dialog-header">
        <h2 id="save-dialog-title" className="save-dialog-title">글 저장</h2>
        <button type="button" className="btn btn-link" onClick={onClose}>닫기</button>
      </div>

      <div className="save-dialog-body">
        <p className="save-dialog-desc">
          웹 페이지 주소를 입력하면 본문을 수집하고 요약을 차례로 준비합니다.
        </p>

        <form noValidate>
          <div className="form-field">
            <label className="form-label" htmlFor="article-url">웹 페이지 주소 (URL)</label>
            <input
              id="article-url"
              name="url"
              type="url"
              className="form-input"
              placeholder="https://blog.example.com/posts/postgres-skip-locked"
              aria-describedby="save-url-help"
              autoComplete="off"
            />
            <p id="save-url-help" className="form-help">http 또는 https 주소만 저장할 수 있습니다.</p>
          </div>
          <p className="form-help">저장한 글과 직접 넣은 본문은 본인만 볼 수 있으며, 그 내용에 대한 책임은 저장한 본인에게 있습니다.</p>

          <div className="save-dialog-actions">
            <button type="button" className="btn" onClick={onClose}>취소</button>
            <button type="submit" className="btn btn-primary" disabled>저장</button>
          </div>
        </form>
      </div>
    </dialog>
  )
}
