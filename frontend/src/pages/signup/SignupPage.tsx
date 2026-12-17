import { Link } from 'react-router'

/** 회원가입 화면의 골격(시안 signup.html). 입력 검사, 신청, 신청 완료 상태는 Task 103에서 붙인다. */
export function SignupPage() {
  return (
    <main id="main-content" className="page-main page-main--narrow">
      <section className="auth-panel" aria-labelledby="signup-heading">
        <header className="auth-header">
          <h1 id="signup-heading" className="auth-title">회원가입</h1>
          <p className="auth-subtitle">laterbox 이용을 신청합니다.</p>
        </header>

        <div className="signup-guide">
          <p>
            집에 있는 노트북 한 대에서 본문 수집과 AI 요약까지 처리하는 개인 서비스라 처리할 수 있는 양이 적습니다.
            그래서 관리자가 승인한 분만 이용할 수 있습니다.
          </p>
          <p>
            별도의 승인 알림은 보내지 않으며, 관리자가 승인한 뒤 로그인 화면에서 로그인할 수 있습니다.
          </p>
        </div>

        <form noValidate>
          <div className="form-field">
            <label className="form-label" htmlFor="signup-name">이름</label>
            <input id="signup-name" name="name" type="text" className="form-input" autoComplete="name" placeholder="이름 입력" />
          </div>

          <div className="form-field">
            <label className="form-label" htmlFor="signup-username">아이디</label>
            <input id="signup-username" name="username" type="text" className="form-input" autoComplete="username" placeholder="아이디 입력" />
          </div>

          <div className="form-field">
            <label className="form-label" htmlFor="signup-password">비밀번호</label>
            <input id="signup-password" name="password" type="password" className="form-input" autoComplete="new-password" placeholder="비밀번호 입력" />
          </div>

          <div className="form-field">
            <label className="form-label" htmlFor="signup-password-confirm">비밀번호 확인</label>
            <input
              id="signup-password-confirm"
              name="passwordConfirm"
              type="password"
              className="form-input"
              autoComplete="new-password"
              placeholder="비밀번호를 한 번 더 입력"
            />
          </div>

          <p className="signup-storage-note">
            입력한 이름, 아이디와 저장한 글은 서비스를 운영하는 노트북과 백업에 보관됩니다.
          </p>
          <p className="signup-storage-note">
            저장한 글과 직접 넣은 본문은 본인만 볼 수 있으며, 그 내용에 대한 책임은 저장한 본인에게 있습니다.
          </p>

          <button type="submit" className="btn btn-primary btn-block" disabled>
            가입 신청
          </button>
        </form>

        <p className="auth-footer">
          이미 계정이 있으신가요? <Link to="/login">로그인으로 돌아가기</Link>
        </p>
      </section>
    </main>
  )
}
