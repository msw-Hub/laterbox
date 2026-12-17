import { Link } from 'react-router'
import { SiteHeader } from '../../components/SiteHeader'
import { useCurrentUser } from '../../lib/useCurrentUser'

/** 읽기 화면의 골격(시안 read.html). 글 조회, 요약, 정제 본문, 읽음 변경, 삭제는 Task 079에서, 본문 직접 넣기는 Task 111에서 붙인다. */
export function ReadPage() {
  const user = useCurrentUser()
  const canChange = user.role !== 'DEMO'

  return (
    <>
      <SiteHeader user={user} current="read" />
      <main id="main-content" className="page-main page-main--reading">
        <div className="reading-topbar">
          <Link to="/">목록으로 돌아가기</Link>
          <div className="reading-topbar-actions">
            {canChange && (
              <>
                <button type="button" className="read-toggle" aria-pressed="false" disabled>
                  <span className="read-toggle-box" aria-hidden="true"></span>
                  <span>안 읽음</span>
                </button>
                <button type="button" className="btn btn-danger" disabled>삭제</button>
              </>
            )}
          </div>
        </div>

        <article aria-labelledby="article-title">
          <header className="reading-header">
            <h1 id="article-title" className="reading-title">글 제목이 여기에 표시됩니다</h1>
            <div className="reading-meta"></div>
          </header>

          <section className="summary-box" aria-labelledby="summary-heading">
            <div className="summary-header">
              <h2 id="summary-heading" className="summary-heading">요약</h2>
            </div>
          </section>

          <div className="article-body"></div>
        </article>
      </main>
    </>
  )
}
