import { Link, useSearchParams } from 'react-router'

/** 로그인 화면의 골격(시안 login.html). 로그인·데모 로그인 동작은 Task 077에서 붙인다. */
export function LoginPage() {
  const [searchParams] = useSearchParams()
  // 세션이 끝나 돌아온 경우에만 안내를 보인다(SCREENS 1.3). 직접 로그아웃했을 때는 보이지 않는다
  const expired = searchParams.get('expired') === '1'

  return (
    <main id="main-content" className="page-main page-main--narrow">
      <section className="auth-panel" aria-labelledby="login-heading">
        <header className="auth-header">
          <h1 id="login-heading" className="auth-title">laterbox</h1>
          <p className="auth-subtitle">저장한 기술 글을 본문과 요약으로 다시 읽습니다.</p>
        </header>

        {expired && (
          <div className="notice notice--info" role="status">
            <p>로그인이 필요합니다. 다시 로그인해 주세요.</p>
          </div>
        )}

        {/* Task 077: 제출 동작, 오류·승인 대기·이용 중지 안내, 로그인 중 상태 */}
        <form noValidate>
          <div className="form-field">
            <label className="form-label" htmlFor="username">아이디</label>
            <input
              id="username"
              name="username"
              type="text"
              className="form-input"
              autoComplete="username"
              placeholder="아이디 입력"
            />
          </div>

          <div className="form-field">
            <label className="form-label" htmlFor="password">비밀번호</label>
            <input
              id="password"
              name="password"
              type="password"
              className="form-input"
              autoComplete="current-password"
              placeholder="비밀번호 입력"
            />
          </div>

          <button type="submit" className="btn btn-primary btn-block" disabled>
            로그인
          </button>
        </form>

        <p className="auth-footer">
          처음이신가요? <Link to="/signup">회원가입</Link>
        </p>

        <hr className="auth-divider" />

        <div className="demo-box">
          <button type="button" className="btn btn-demo btn-block" disabled>
            데모로 둘러보기
          </button>
          <p className="demo-note">
            데모 계정은 읽기 전용입니다. 글을 읽고 검색할 수 있으며, 저장·읽음 변경·삭제는 할 수 없습니다.
          </p>
        </div>
      </section>
    </main>
  )
}
