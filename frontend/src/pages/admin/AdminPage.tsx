import { useEffect, useRef, useState } from 'react'
import { Link, useFetcher, useLoaderData, useRevalidator } from 'react-router'
import type { MemberAction } from '../../api/members'
import type { Member } from '../../api/types'
import { SiteHeader } from '../../components/SiteHeader'
import { useCurrentUser } from '../../lib/useCurrentUser'
import type { AdminActionResult, AdminLoaderData } from './adminData'
import { MemberRow } from './MemberRow'
import type { ConfirmAction } from './MemberRow'

interface OpenConfirm {
  memberId: number
  action: ConfirmAction
  resultAtOpen: AdminActionResult | undefined // 열 때의 처리 결과. 새 결과가 오면 상자를 닫은 것으로 본다
}

/** 회원 관리 화면(시안 admin.html). 목록은 loader 결과를 그대로 그리고, 처리 뒤에는 React Router가 다시 불러온다. */
export function AdminPage() {
  const user = useCurrentUser()
  const loaderData = useLoaderData() as AdminLoaderData
  const revalidator = useRevalidator()
  const fetcher = useFetcher<AdminActionResult>()
  const [confirm, setConfirm] = useState<OpenConfirm | null>(null)
  const titleRef = useRef<HTMLHeadingElement>(null)
  const noticeRef = useRef<HTMLDivElement>(null)
  const listsRef = useRef<HTMLDivElement>(null)
  const openerRef = useRef<HTMLButtonElement | null>(null) // 확인 상자를 연 버튼(닫을 때 포커스를 돌려준다)
  const submittedRef = useRef<{ action: MemberAction; memberId: number; pendingIndex: number } | null>(null)

  const busy = fetcher.state !== 'idle'
  const openConfirm = confirm && (busy || fetcher.data === confirm.resultAtOpen) ? confirm : null

  // 처리한 버튼이 사라지거나 비활성화되면 포커스를 잃으므로, 목록이 다시 그려진 뒤 옮긴다(SCREENS 7.2)
  useEffect(() => {
    const submitted = submittedRef.current
    const result = fetcher.data
    if (!submitted || !result || fetcher.state !== 'idle') return
    submittedRef.current = null

    const find = (action: MemberAction) =>
      listsRef.current?.querySelector<HTMLButtonElement>(`[data-action="${action}"][data-member-id="${submitted.memberId}"]`)
    let target: HTMLElement | null | undefined
    if (!result.ok) {
      target = find(submitted.action) // 실패하면 눌렀던 자리
    } else if (submitted.action === 'suspend') {
      target = find('restore')
    } else if (submitted.action === 'restore') {
      target = find('suspend')
    } else {
      // 승인·거절은 그 줄이 대기 목록에서 빠지므로 같은 자리(다음 대기 신청)의 승인 버튼으로 간다
      const buttons = listsRef.current?.querySelectorAll<HTMLButtonElement>('[data-action="approve"]')
      if (buttons?.length) target = buttons[Math.min(submitted.pendingIndex, buttons.length - 1)]
    }
    ;(target ?? noticeRef.current)?.focus()
  }, [fetcher.data, fetcher.state])

  /** 확인 상자를 닫고 연 버튼으로 포커스를 돌려준다. */
  function cancelConfirm() {
    setConfirm(null)
    openerRef.current?.focus()
  }

  /** 다시 불러온다. 누른 버튼은 자리 표시 줄로 바뀌어 사라지므로 포커스를 먼저 제목으로 옮긴다. */
  function retry() {
    titleRef.current?.focus()
    revalidator.revalidate()
  }

  /** 승인 대기나 회원 목록의 줄들을 그린다. */
  function rows(members: Member[]) {
    return members.map((member, index) => (
      <MemberRow
        key={member.id}
        member={member}
        fetcher={fetcher}
        confirm={openConfirm?.memberId === member.id ? openConfirm.action : null}
        onOpenConfirm={(action, opener) => {
          openerRef.current = opener
          setConfirm({ memberId: member.id, action, resultAtOpen: fetcher.data })
        }}
        onCancelConfirm={cancelConfirm}
        onSubmit={(action) => {
          submittedRef.current = { action, memberId: member.id, pendingIndex: index }
          // 다른 줄의 확인 상자가 열려 있으면 닫는다(그 줄이 처리 중인 것처럼 보이지 않게)
          if (confirm && confirm.memberId !== member.id) setConfirm(null)
        }}
      />
    ))
  }

  // 결과 화면을 고른다
  let body
  if (loaderData.status === 'error' && revalidator.state !== 'idle') {
    body = (
      <section aria-label="회원 목록 불러오는 중" aria-busy="true">
        <p className="sr-only">회원 목록을 불러오는 중입니다.</p>
        {[0, 1, 2].map((index) => (
          <div className="loading-row" key={index}>
            <div className="loading-bar loading-bar--title"></div>
            <div className="loading-bar loading-bar--meta"></div>
          </div>
        ))}
      </section>
    )
  } else if (loaderData.status !== 'ok') {
    body = (
      <section className="state-panel" role="alert">
        <h2 className="state-panel-title">회원 목록을 불러오지 못했습니다</h2>
        <p className="state-panel-desc">일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요.</p>
        <button type="button" className="btn" onClick={retry}>다시 시도</button>
      </section>
    )
  } else {
    const { pendingMembers, members } = loaderData
    body = (
      <div ref={listsRef}>
        <section className="admin-section admin-section--pending" aria-labelledby="pending-heading">
          <div className="admin-section-header">
            <h2 id="pending-heading" className="admin-section-title">승인 대기</h2>
            <span className="admin-section-count">{pendingMembers.length}명</span>
          </div>
          {pendingMembers.length === 0 && <p className="admin-empty-inline">승인 대기 중인 가입 신청이 없습니다.</p>}
          <ul className="member-list">{rows(pendingMembers)}</ul>
        </section>

        <section className="admin-section" aria-labelledby="members-heading">
          <div className="admin-section-header">
            <h2 id="members-heading" className="admin-section-title">회원 목록</h2>
            <span className="admin-section-count">{members.length}명</span>
          </div>
          {members.length === 0 && <p className="admin-empty-inline">아직 승인한 회원이 없습니다.</p>}
          <ul className="member-list">{rows(members)}</ul>
        </section>
      </div>
    )
  }

  return (
    <>
      <SiteHeader user={user} current="admin" />
      <main id="main-content" className="page-main">
        {loaderData.status === 'forbidden' ? (
          // 회원·데모가 주소로 직접 들어온 경우의 안내. 실제 차단은 서버(403 ADMIN_REQUIRED)가 한다
          <section className="state-panel" role="alert">
            <h1 className="state-panel-title">접근 권한이 없습니다</h1>
            <p className="state-panel-desc">
              회원 관리는 관리자만 이용할 수 있습니다. 목록 화면으로 돌아가 주세요.
            </p>
            <Link className="btn btn-primary" to="/">목록으로 돌아가기</Link>
          </section>
        ) : (
          <div>
            <header className="admin-header">
              <h1 ref={titleRef} className="admin-title" tabIndex={-1}>회원 관리</h1>
              <p className="admin-desc">가입 신청을 승인하거나 기존 회원의 이용 상태를 관리합니다.</p>
            </header>

            {/* 안내 자리는 항상 그려 둔다. 새로 생긴 live region은 화면 낭독기가 읽지 않는 경우가 많다 */}
            <div aria-live="polite">
              {!busy && fetcher.data && (
                <div
                  ref={noticeRef}
                  className={fetcher.data.ok ? 'notice notice--info' : 'notice notice--error'}
                  role={fetcher.data.ok ? undefined : 'alert'}
                  tabIndex={-1}
                >
                  <p>{fetcher.data.message}</p>
                </div>
              )}
            </div>

            {body}
          </div>
        )}
      </main>
    </>
  )
}
