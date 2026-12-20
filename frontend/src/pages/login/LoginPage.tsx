import { Form, Link, useActionData, useNavigation, useSearchParams } from 'react-router'
import type { LoginActionResult } from './loginAction'

/** 로그인 화면(시안 login.html). 로그인과 데모 로그인은 loginAction이 처리하고, 이 화면은 진행 상태와 실패 안내를 보여 준다. */
export function LoginPage() {
  const [searchParams] = useSearchParams()
  const result = useActionData() as LoginActionResult | undefined
  const navigation = useNavigation()
  const isSubmitting = navigation.state === 'submitting'
  // 세션이 끝나 돌아온 경우에만 안내를 보인다(SCREENS 1.3). 직접 로그아웃했을 때는 보이지 않는다
  const expired = searchParams.get('expired') === '1'
  // 로그인 뒤 돌아갈 곳(Task 107). 검사는 loginAction이 하고, 여기서는 폼과 회원가입 링크에 그대로 넘긴다
  const next = searchParams.get('next')
  const signupTo = next ? `/signup?${new URLSearchParams({ next }).toString()}` : '/signup'

  // 승인 대기·이용 중지는 입력이 틀린 것이 아니므로 로그인 실패일 때만 입력칸을 오류로 표시한다(시안)
  const isCredentialError = result?.errorCode === 'INVALID_CREDENTIALS'
  // 데모 로그인 실패는 입력칸과 관계없으므로 아이디·비밀번호 로그인 실패일 때만 입력칸과 안내를 연결한다(시안)
  const errorId = result?.intent === 'login' ? 'login-error' : undefined

  return (
    <main id="main-content" className="page-main page-main--narrow">
      <section className="auth-panel" aria-labelledby="login-heading">
        <header className="auth-header">
          <h1 id="login-heading" className="auth-title">laterbox</h1>
          <p className="auth-subtitle">저장한 기술 글을 본문과 요약으로 다시 읽습니다.</p>
        </header>

        {expired && !result && (
          <div className="notice notice--info" role="status">
            <p>로그인이 필요합니다. 다시 로그인해 주세요.</p>
          </div>
        )}

        {result && (
          <div
            id="login-error"
            className={result.errorCode === 'ACCOUNT_PENDING' ? 'notice notice--warn' : 'notice notice--error'}
            role="alert"
          >
            <p>{result.message}</p>
          </div>
        )}

        {/* replace: 로그인 뒤 뒤로 가기를 눌렀을 때 로그인 화면이 다시 나오지 않게 이동 기록에서 바꿔 끼운다 */}
        <Form method="post" noValidate replace>
          {next && <input type="hidden" name="next" value={next} />}
          <div className="form-field">
            <label className="form-label" htmlFor="username">아이디</label>
            <input
              id="username"
              name="username"
              type="text"
              className="form-input"
              autoComplete="username"
              placeholder="아이디 입력"
              disabled={isSubmitting}
              aria-invalid={isCredentialError || undefined}
              aria-describedby={errorId}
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
              disabled={isSubmitting}
              aria-invalid={isCredentialError || undefined}
              aria-describedby={errorId}
            />
          </div>

          <button type="submit" name="intent" value="login" className="btn btn-primary btn-block" disabled={isSubmitting}>
            {isSubmitting ? '로그인 중...' : '로그인'}
          </button>
        </Form>

        <p className="auth-footer">
          처음이신가요? <Link to={signupTo}>회원가입</Link>
        </p>

        <hr className="auth-divider" />

        <div className="demo-box">
          {/* 로그인 폼과 별개의 폼이라 데모 로그인에는 아이디·비밀번호 값이 따라가지 않는다 */}
          <Form method="post" replace>
            <button type="submit" name="intent" value="demo" className="btn btn-demo btn-block" disabled={isSubmitting}>
              데모로 둘러보기
            </button>
          </Form>
          <p className="demo-note">
            데모 계정은 읽기 전용입니다. 글을 읽고 검색할 수 있으며, 저장·읽음 변경·삭제는 할 수 없습니다.
          </p>
        </div>
      </section>
    </main>
  )
}
