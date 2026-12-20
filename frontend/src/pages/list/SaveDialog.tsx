import { useEffect, useRef, useState } from 'react'
import type { FormEvent, MutableRefObject, SyntheticEvent } from 'react'
import { Link, useFetcher } from 'react-router'
import { BLANK_URL_VIEW } from '../../lib/saveMessages'
import type { ListActionResult } from './listData'

interface SaveDialogProps {
  open: boolean
  initialUrl: string // 빠른 저장(/save?url=…)으로 받은 주소. 없으면 빈 문자열
  onClose: () => void
  onAccepted: () => void // 저장 요청이 접수됐을 때(202). 창을 닫고 목록 위 안내를 보인다
}

/** 목록 위에 뜨는 글 저장 창(시안 list.html의 dialog). 열려 있는 동안에만 입력 부분을 만들어 열 때마다 처음 상태로 시작한다. */
export function SaveDialog({ open, initialUrl, onClose, onAccepted }: SaveDialogProps) {
  const dialogRef = useRef<HTMLDialogElement>(null)
  const savingRef = useRef(false) // 저장 요청 중인지(입력 부분이 알려 준다)

  // 브라우저 기능(<dialog>.showModal)을 쓰므로 effect를 쓴다. 닫으면 열었던 버튼으로 포커스가 돌아간다
  useEffect(() => {
    const dialog = dialogRef.current
    if (!dialog) return
    if (open && !dialog.open) {
      dialog.showModal()
      // 열릴 때 URL 입력칸에 포커스를 둔다(SCREENS 5.3)
      dialog.querySelector<HTMLInputElement>('#article-url')?.focus()
    }
    if (!open && dialog.open) dialog.close()
  }, [open])

  // 저장 중에는 Esc로 닫지 않는다. 닫히면 접수돼도 목록 위 접수 안내가 뜨지 않는다
  function handleCancel(event: SyntheticEvent<HTMLDialogElement>) {
    if (savingRef.current) event.preventDefault()
  }

  return (
    <dialog ref={dialogRef} className="save-dialog" aria-labelledby="save-dialog-title" onClose={onClose} onCancel={handleCancel}>
      <div className="save-dialog-header">
        <h2 id="save-dialog-title" className="save-dialog-title">글 저장</h2>
        <button type="button" className="btn btn-link" onClick={onClose}>닫기</button>
      </div>
      {open && <SaveForm initialUrl={initialUrl} onClose={onClose} onAccepted={onAccepted} savingRef={savingRef} />}
    </dialog>
  )
}

/** 저장 입력과 결과 안내(이미 저장됨, 잘못된 주소, 하루 한도 초과 등). */
function SaveForm({ initialUrl, onClose, onAccepted, savingRef }: Omit<SaveDialogProps, 'open'> & { savingRef: MutableRefObject<boolean> }) {
  const fetcher = useFetcher<ListActionResult>()
  const inputRef = useRef<HTMLInputElement>(null)
  const noticeRef = useRef<HTMLDivElement>(null)
  const [blank, setBlank] = useState(false) // 주소를 비우고 저장을 눌렀다(서버에 보내지 않는다)
  const saving = fetcher.state !== 'idle'

  // 저장 중인지 창(부모)에 알려 Esc 닫기를 막게 한다
  useEffect(() => {
    savingRef.current = saving
  }, [saving, savingRef])
  const saved = fetcher.data?.saved
  const view = blank ? BLANK_URL_VIEW : fetcher.data?.saveError

  // 접수되면 창을 닫는다. 새 글은 action 뒤 loader가 다시 불러 목록에 그린다
  useEffect(() => {
    if (saved?.kind === 'accepted') onAccepted()
  }, [saved, onAccepted])

  // 서버 결과가 새로 오면 포커스를 옮긴다(브라우저 기능). 잘못된 주소는 입력칸, 나머지는 안내 상자(SCREENS 5.3).
  // 입력 중 빈 주소 안내가 사라질 때는 옮기지 않는다(빈 주소는 handleSubmit에서 입력칸에 포커스를 둔다)
  const result = fetcher.data
  useEffect(() => {
    if (saving || !result) return
    if (result.saveError?.kind === 'invalid') inputRef.current?.focus()
    else if (result.saveError || result.saved?.kind === 'duplicate') noticeRef.current?.focus()
  }, [saving, result])

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    if (!inputRef.current?.value.trim()) {
      event.preventDefault()
      setBlank(true)
      inputRef.current?.focus()
    }
  }

  const showDuplicate = !blank && saved?.kind === 'duplicate'
  const invalid = view?.kind === 'invalid'

  return (
    <div className="save-dialog-body">
      <p className="save-dialog-desc">
        웹 페이지 주소를 입력하면 본문을 수집하고 요약을 차례로 준비합니다.
      </p>

      {showDuplicate && saved && (
        <div id="save-feedback" ref={noticeRef} className="notice notice--warn" role="status" tabIndex={-1}>
          <p><strong>이미 저장된 글입니다.</strong></p>
          <p>새 작업을 만들지 않았고 오늘의 저장 한도에서도 차감되지 않았습니다.</p>
          <div className="notice-actions">
            <Link className="btn btn-sm" to={`/articles/${saved.articleId}`}>기존 글 보러 가기</Link>
          </div>
        </div>
      )}
      {view && (
        <div id="save-feedback" ref={noticeRef} className="notice notice--error" role="alert" tabIndex={-1}>
          <p><strong>{view.title}</strong></p>
          {view.detail && <p>{view.detail}</p>}
        </div>
      )}

      <fetcher.Form method="post" noValidate onSubmit={handleSubmit}>
        <input type="hidden" name="intent" value="save" />
        <div className="form-field">
          <label className="form-label" htmlFor="article-url">웹 페이지 주소 (URL)</label>
          <input
            ref={inputRef}
            id="article-url"
            name="url"
            type="url"
            className="form-input"
            placeholder="https://blog.example.com/posts/postgres-skip-locked"
            aria-describedby={invalid ? 'save-url-help save-feedback' : 'save-url-help'}
            aria-invalid={invalid ? true : undefined}
            autoComplete="off"
            defaultValue={initialUrl /* 받은 주소는 입력칸 값(글자)으로만 넣는다. HTML로 쓰지 않는다(Task 107) */}
            disabled={saving}
            onInput={() => setBlank(false)}
          />
          <p id="save-url-help" className="form-help">http 또는 https 주소만 저장할 수 있습니다.</p>
        </div>
        <p className="form-help">저장한 글과 직접 넣은 본문은 본인만 볼 수 있으며, 그 내용에 대한 책임은 저장한 본인에게 있습니다.</p>

        <div className="save-dialog-actions">
          <button type="button" className="btn" disabled={saving} onClick={onClose}>취소</button>
          <button type="submit" className="btn btn-primary" disabled={saving}>{saving ? '저장 중...' : '저장'}</button>
        </div>
      </fetcher.Form>

      <BookmarkletGuide />
    </div>
  )
}

/** 빠른 저장 버튼(북마클릿) 설치 안내. 즐겨찾기 막대로 끌어다 놓으면, 다른 사이트에서 눌렀을 때 그 페이지 주소로 /save?url=…를 새 탭에 연다(FR-17). */
function BookmarkletGuide() {
  const linkRef = useRef<HTMLAnchorElement>(null)

  // React 19는 JSX의 href에 javascript: 주소를 넣으면 막으므로 브라우저 기능(setAttribute)으로 넣는다.
  // 우리 사이트 주소는 화면이 열린 주소(origin)에서 얻는다. 이 코드는 다른 사이트에서 실행되며 주소를 여는 일만 한다(API를 부르지 않는다)
  useEffect(() => {
    const code = `javascript:(function(){window.open('${window.location.origin}/save?url='+encodeURIComponent(location.href),'_blank','noopener')})()`
    linkRef.current?.setAttribute('href', code)
  }, [])

  return (
    <details className="bookmarklet-guide">
      <summary>빠른 저장 버튼 설치</summary>
      <p className="form-help">
        아래 버튼을 브라우저의 즐겨찾기 막대로 끌어다 놓으세요. 읽던 페이지에서 누르면 그 주소가 채워진 저장 창이 새 탭으로 열립니다.
      </p>
      {/* 여기서 누르면 이 화면의 보안 정책(CSP)이 막으므로 누름을 무시한다. 끌어다 놓기만 쓴다 */}
      <a ref={linkRef} className="btn btn-sm bookmarklet-link" onClick={(event) => event.preventDefault()}>
        laterbox에 저장
      </a>
      <p className="form-help">일부 사이트에서는 버튼이 동작하지 않을 수 있습니다. 그때는 주소를 복사해 저장해 주세요.</p>
    </details>
  )
}
