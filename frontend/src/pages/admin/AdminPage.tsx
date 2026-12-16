import { Link } from 'react-router'
import { SiteHeader } from '../../components/SiteHeader'
import { useCurrentUser } from '../../lib/useCurrentUser'

/** 회원 관리 화면의 골격(시안 admin.html). 회원 목록과 승인·거절·이용 중지·다시 허용은 Task 104에서 붙인다. */
export function AdminPage() {
  const user = useCurrentUser()

  return (
    <>
      <SiteHeader user={user} current="admin" />
      <main id="main-content" className="page-main">
        {user.role !== 'ADMIN' ? (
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
              <h1 className="admin-title">회원 관리</h1>
              <p className="admin-desc">가입 신청을 승인하거나 기존 회원의 이용 상태를 관리합니다.</p>
            </header>

            {/* Task 104: loader로 GET /api/admin/members를 불러와 두 목록과 로딩·오류 상태를 채운다 */}
            <section className="admin-section admin-section--pending" aria-labelledby="pending-heading">
              <div className="admin-section-header">
                <h2 id="pending-heading" className="admin-section-title">승인 대기</h2>
              </div>
              <ul className="member-list"></ul>
            </section>

            <section className="admin-section" aria-labelledby="members-heading">
              <div className="admin-section-header">
                <h2 id="members-heading" className="admin-section-title">회원 목록</h2>
              </div>
              <ul className="member-list"></ul>
            </section>
          </div>
        )}
      </main>
    </>
  )
}
