import { useEffect, useRef } from 'react'
import { Form, Link, useActionData, useNavigation, useSearchParams } from 'react-router'
import type { SignupActionResult, SignupField } from './signupAction'

// 입력칸은 모양이 같아 목록으로 그린다(순서는 시안 signup.html)
const FIELDS: { name: SignupField; label: string; type: 'text' | 'password'; autoComplete: string; placeholder: string }[] = [
  { name: 'name', label: '이름', type: 'text', autoComplete: 'name', placeholder: '이름 입력' },
  { name: 'username', label: '아이디', type: 'text', autoComplete: 'username', placeholder: '아이디 입력' },
  { name: 'password', label: '비밀번호', type: 'password', autoComplete: 'new-password', placeholder: '비밀번호 입력' },
  {
    name: 'passwordConfirm',
    label: '비밀번호 확인',
    type: 'password',
    autoComplete: 'new-password',
    placeholder: '비밀번호를 한 번 더 입력',
  },
]

/** 회원가입 화면(시안 signup.html). 신청은 signupAction이 처리하고, 이 화면은 진행 상태·오류·신청 완료를 보여 준다. */
export function SignupPage() {
  const result = useActionData() as SignupActionResult | undefined
  const isSubmitting = useNavigation().state === 'submitting'
  const panelRef = useRef<HTMLElement>(null)
  // 로그인 화면에서 넘어왔다면 돌아갈 곳(next)을 다시 로그인 화면으로 이어 준다(Task 107). 검사는 로그인할 때 한다
  const [searchParams] = useSearchParams()
  const next = searchParams.get('next')
  const loginTo = next ? `/login?${new URLSearchParams({ next }).toString()}` : '/login'
  // 다시 보내는 동안에는 지난 오류를 지운다
  const failure = !isSubmitting && result && !result.completed ? result : undefined

  // 결과가 오면 완료 안내, 첫 오류 입력칸, 상단 오류 상자 가운데 해당하는 곳으로 포커스를 옮긴다(SCREENS 3.2)
  useEffect(() => {
    if (!result || isSubmitting) return
    panelRef.current?.querySelector<HTMLElement>('[aria-invalid="true"], [data-focus]')?.focus()
  }, [result, isSubmitting])

  return (
    <main id="main-content" className="page-main page-main--narrow">
      <section ref={panelRef} className="auth-panel" aria-labelledby="signup-heading">
        <header className="auth-header">
          <h1 id="signup-heading" className="auth-title">회원가입</h1>
          <p className="auth-subtitle">laterbox 이용을 신청합니다.</p>
        </header>

        {result?.completed ? (
          // 가입은 로그인이 아니므로 승인 뒤에 로그인할 수 있다고만 알린다(FR-14)
          <div role="status" tabIndex={-1} data-focus>
            <div className="notice notice--info">
              <p><strong>가입 신청이 접수되었습니다.</strong></p>
              <p>
                관리자가 확인해 승인한 뒤 로그인할 수 있습니다. 별도의 승인 알림은 없으므로 잠시 뒤 로그인 화면에서 확인해
                주세요.
              </p>
            </div>
            <Link to="/login" className="btn btn-primary btn-block">로그인 화면으로 가기</Link>
          </div>
        ) : (
          <>
            <div className="signup-guide">
              <p>
                집에 있는 노트북 한 대에서 본문 수집과 AI 요약까지 처리하는 개인 서비스라 처리할 수 있는 양이 적습니다.
                그래서 관리자가 승인한 분만 이용할 수 있습니다.
              </p>
              <p>
                별도의 승인 알림은 보내지 않으며, 관리자가 승인한 뒤 로그인 화면에서 로그인할 수 있습니다.
              </p>
            </div>

            {failure?.message && (
              <div className="notice notice--error" role="alert" tabIndex={-1} data-focus>
                <p>{failure.message}</p>
              </div>
            )}

            <Form method="post" noValidate>
              {FIELDS.map((field) => {
                const id = `signup-${field.name}`
                const error = failure?.fieldErrors[field.name]
                return (
                  <div className="form-field" key={field.name}>
                    <label className="form-label" htmlFor={id}>{field.label}</label>
                    <input
                      id={id}
                      name={field.name}
                      type={field.type}
                      className="form-input"
                      autoComplete={field.autoComplete}
                      placeholder={field.placeholder}
                      disabled={isSubmitting}
                      aria-invalid={error ? true : undefined}
                      aria-describedby={error ? `${id}-error` : undefined}
                    />
                    {error && <p id={`${id}-error`} className="form-error">{error}</p>}
                  </div>
                )
              })}

              <p className="signup-storage-note">
                입력한 이름, 아이디와 저장한 글은 서비스를 운영하는 노트북과 백업에 보관됩니다.
              </p>
              <p className="signup-storage-note">
                저장한 글과 직접 넣은 본문은 본인만 볼 수 있으며, 그 내용에 대한 책임은 저장한 본인에게 있습니다.
              </p>

              <button type="submit" className="btn btn-primary btn-block" disabled={isSubmitting}>
                {isSubmitting ? '신청 중...' : '가입 신청'}
              </button>
            </Form>

            <p className="auth-footer">
              이미 계정이 있으신가요? <Link to={loginTo}>로그인으로 돌아가기</Link>
            </p>
          </>
        )}
      </section>
    </main>
  )
}
