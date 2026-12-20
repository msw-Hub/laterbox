import { Link, useFetcher } from 'react-router'
import type { CurrentUser } from '../api/types'

interface SiteHeaderProps {
  user: CurrentUser
  current: 'list' | 'read' | 'admin'
  onOpenSave?: () => void // 목록 화면에서만 넘긴다. 없으면 목록 화면의 저장 창으로 이동한다
  tourSaveButton?: boolean // 데모 안내 투어의 저장 단계: 데모에게도 저장 버튼을 잠시 보이고 누르기를 유도한다(Task 109)
}

/** 목록·읽기·회원 관리가 함께 쓰는 머리글과 그 아래 데모 안내 띠. 역할별 버튼 숨김은 안내일 뿐이고 차단은 서버가 한다(SEC-05, SEC-09). */
export function SiteHeader({ user, current, onOpenSave, tourSaveButton = false }: SiteHeaderProps) {
  const logoutFetcher = useFetcher<{ message: string }>()
  const isAdmin = user.role === 'ADMIN'
  const canSave = user.role !== 'DEMO' || tourSaveButton

  return (
    <>
      <header className="site-header">
        <div className="site-header-inner">
          <Link className="site-brand" to="/">laterbox</Link>
          <nav className="site-nav" aria-label="주요 메뉴">
            {current === 'admin' && <Link className="btn btn-link" to="/">목록</Link>}
            {isAdmin && (
              <Link
                className={current === 'admin' ? 'btn btn-link nav-current' : 'btn btn-link'}
                to="/admin"
                aria-current={current === 'admin' ? 'page' : undefined}
              >
                회원 관리
              </Link>
            )}
            {canSave && current !== 'admin' && (onOpenSave ? (
              <button
                type="button"
                className={tourSaveButton ? 'btn btn-primary tour-interactive-target' : 'btn btn-primary'}
                data-tour="save-btn"
                onClick={onOpenSave}
              >
                <span className="btn-plus" aria-hidden="true">+</span>글 저장
              </button>
            ) : (
              <Link className="btn btn-primary" to="/?save=1">
                <span className="btn-plus" aria-hidden="true">+</span>글 저장
              </Link>
            ))}
            <logoutFetcher.Form method="post" action="/logout">
              <button type="submit" className="btn btn-link" disabled={logoutFetcher.state !== 'idle'}>
                로그아웃
              </button>
            </logoutFetcher.Form>
          </nav>
        </div>
      </header>
      {logoutFetcher.state === 'idle' && logoutFetcher.data?.message && (
        <div className="notice notice--error" role="alert">
          <p>로그아웃하지 못했습니다. {logoutFetcher.data.message}</p>
        </div>
      )}
      {user.role === 'DEMO' && (
        <div className="demo-banner">
          <div className="demo-banner-inner">
            <span>데모 계정으로 보는 중입니다. 읽기 전용이므로 저장·읽음 변경·삭제는 할 수 없습니다.</span>
            <Link className="btn btn-sm demo-banner-action" to="/?tour=1">안내 다시 보기</Link>
          </div>
        </div>
      )}
    </>
  )
}
