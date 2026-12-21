import { useEffect, useRef } from 'react'
import type { KeyboardEvent, MouseEvent } from 'react'
import type { FetcherWithComponents } from 'react-router'
import type { MemberAction } from '../../api/members'
import type { Member } from '../../api/types'
import { formatDate } from '../../lib/format'
import type { AdminActionResult } from './adminData'

export type ConfirmAction = 'reject' | 'suspend' // 인라인 확인을 거치는 동작

interface MemberRowProps {
  member: Member
  fetcher: FetcherWithComponents<AdminActionResult> // 화면 전체가 하나를 함께 쓴다(줄이 사라져도 결과가 남게)
  confirm: ConfirmAction | null // 이 줄에 펼친 확인 상자
  onOpenConfirm: (action: ConfirmAction, opener: HTMLButtonElement) => void
  onCancelConfirm: () => void
  onSubmit: (action: MemberAction) => void // 처리 뒤 포커스를 옮길 자리를 기억하게 알린다
}

/** 요청에 실어 보낼 회원 정보(이름·아이디는 결과 안내 문구에만 쓴다). */
function MemberFields({ member }: { member: Member }) {
  return (
    <>
      <input type="hidden" name="memberId" value={member.id} />
      <input type="hidden" name="name" value={member.name} />
      <input type="hidden" name="username" value={member.username} />
    </>
  )
}

/** 거절·이용 중지 확인 상자(시안 admin.html). 브라우저 기본 confirm 대신 해당 줄 아래에 펼친다. */
function MemberConfirmBox({ member, fetcher, action, onCancel, onSubmit }: {
  member: Member
  fetcher: FetcherWithComponents<AdminActionResult>
  action: ConfirmAction
  onCancel: () => void
  onSubmit: (action: MemberAction) => void
}) {
  const cancelRef = useRef<HTMLButtonElement>(null)
  const busy = fetcher.state !== 'idle'
  const isReject = action === 'reject'
  const titleId = `confirm-title-${member.id}`
  const descId = `confirm-desc-${member.id}`
  const okLabel = isReject ? '거절하기' : '이용 중지하기'

  // 열릴 때 안전한 쪽인 `취소`에 포커스를 둔다
  useEffect(() => {
    cancelRef.current?.focus()
  }, [])

  // 요청 중에는 Esc로 닫지 않는다
  function handleKeyDown(event: KeyboardEvent<HTMLDivElement>) {
    if (event.key === 'Escape' && !busy) onCancel()
  }

  return (
    <div
      className="member-inline-confirm"
      role="alertdialog"
      aria-labelledby={titleId}
      aria-describedby={descId}
      onKeyDown={handleKeyDown}
    >
      <p id={titleId} className="delete-confirm-title">
        {member.name}({member.username}){isReject ? '님의 가입 신청을 거절할까요?' : '님의 이용을 중지할까요?'}
      </p>
      <p id={descId} className="delete-confirm-desc">
        {isReject
          ? '거절하면 신청 정보가 모두 지워지며 되돌릴 수 없습니다.'
          : '이용이 중지되면 해당 회원은 바로 로그아웃되며, 다시 허용하기 전까지 로그인할 수 없습니다.'}
      </p>
      <fetcher.Form method="post" className="delete-confirm-actions" onSubmit={() => onSubmit(action)}>
        <MemberFields member={member} />
        <button type="submit" name="intent" value={action} className="btn btn-danger-solid btn-sm" disabled={busy} aria-label={`${member.name} ${okLabel}`}>
          {busy ? '처리 중...' : okLabel}
        </button>
        <button ref={cancelRef} type="button" className="btn btn-sm" disabled={busy} onClick={onCancel} aria-label={`${member.name} 취소`}>
          취소
        </button>
      </fetcher.Form>
    </div>
  )
}

/** 회원 한 줄: 이름, 아이디, 신청일, 상태와 상태별 버튼. 이름·아이디는 사용자 입력이므로 글자로만 그린다(PRD 5.3). */
export function MemberRow({ member, fetcher, confirm, onOpenConfirm, onCancelConfirm, onSubmit }: MemberRowProps) {
  const busy = fetcher.state !== 'idle'

  /** 승인·다시 허용처럼 확인 없이 바로 보내는 버튼. */
  function directButton(action: MemberAction, label: string, className: string) {
    return (
      <fetcher.Form method="post" onSubmit={() => onSubmit(action)}>
        <MemberFields member={member} />
        <button
          type="submit"
          name="intent"
          value={action}
          className={className}
          disabled={busy}
          aria-label={`${member.name} ${label}`}
          data-action={action}
          data-member-id={member.id}
        >
          {label}
        </button>
      </fetcher.Form>
    )
  }

  /** 확인 상자를 여는 버튼. */
  function confirmButton(action: ConfirmAction, label: string) {
    return (
      <button
        type="button"
        className="btn btn-danger btn-sm"
        disabled={busy}
        aria-label={`${member.name} ${label}`}
        data-action={action}
        data-member-id={member.id}
        onClick={(event: MouseEvent<HTMLButtonElement>) => onOpenConfirm(action, event.currentTarget)}
      >
        {label}
      </button>
    )
  }

  return (
    <li className="member-row">
      <div className="member-row-main">
        <div className="member-info">
          <div className="member-identity">
            <span className="member-name">{member.name}</span>
            <span className="member-id">{member.username}</span>
          </div>
          <div className="member-meta">
            <span className="meta-date">신청일 {formatDate(member.appliedAt)}</span>
            {member.status === 'PENDING' && <span className="status-pill status-pill--warn">승인 대기</span>}
            {member.status === 'APPROVED' && <span className="status-quiet">승인됨</span>}
            {member.status === 'SUSPENDED' && <span className="status-pill status-pill--error">이용 중지</span>}
          </div>
        </div>
        <div className="member-actions">
          {member.status === 'PENDING' && (
            <>
              {directButton('approve', '승인', 'btn btn-primary btn-sm')}
              {confirmButton('reject', '거절')}
            </>
          )}
          {member.status === 'APPROVED' && confirmButton('suspend', '이용 중지')}
          {member.status === 'SUSPENDED' && directButton('restore', '다시 허용', 'btn btn-sm')}
        </div>
      </div>
      {confirm && (
        <MemberConfirmBox member={member} fetcher={fetcher} action={confirm} onCancel={onCancelConfirm} onSubmit={onSubmit} />
      )}
    </li>
  )
}
