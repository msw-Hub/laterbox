import type { ActionFunctionArgs } from 'react-router'
import { signup } from '../../api/auth'
import { ApiError } from '../../api/client'
import type { FieldError } from '../../api/types'
import { errorMessage } from '../../lib/errorMessages'

export type SignupField = 'name' | 'username' | 'password' | 'passwordConfirm'
export type SignupFieldErrors = Partial<Record<SignupField, string>>

export type SignupActionResult =
  | { completed: true }
  | {
      completed: false
      fieldErrors: SignupFieldErrors // 입력칸 아래에 보일 문구
      message: string | null // 특정 칸의 문제가 아닐 때 폼 위에 보일 문구
    }

/** 서버의 fieldErrors를 화면의 입력칸별 문구로 옮긴다. 한 칸에 여러 개면 첫 문구만 쓴다. */
function toFieldErrors(errors: FieldError[]): SignupFieldErrors {
  const result: SignupFieldErrors = {}
  for (const { field, message } of errors) {
    if (field === 'name' || field === 'username' || field === 'password') result[field] ??= message
  }
  return result
}

/** 가입 신청 폼 제출을 처리한다. 성공해도 로그인되지 않으므로 이동하지 않고 완료 표시를 돌려준다. */
export async function signupAction({ request }: ActionFunctionArgs): Promise<SignupActionResult> {
  // 1. 폼 값을 읽는다. 비밀번호는 결과에 담지 않아 화면 상태에 남지 않는다
  const form = await request.formData()
  const name = String(form.get('name') ?? '')
  const username = String(form.get('username') ?? '')
  const password = String(form.get('password') ?? '')
  const passwordConfirm = String(form.get('passwordConfirm') ?? '')

  // 2. 빈 칸과 비밀번호 확인만 화면에서 먼저 거른다. 글자 수 등 규칙 검사는 서버가 한다
  const fieldErrors: SignupFieldErrors = {}
  if (!name.trim()) fieldErrors.name = '이름을 입력해 주세요.'
  if (!username) fieldErrors.username = '아이디를 입력해 주세요.'
  if (!password) fieldErrors.password = '비밀번호를 입력해 주세요.'
  if (password !== passwordConfirm) fieldErrors.passwordConfirm = '비밀번호가 서로 일치하지 않습니다.'
  if (Object.keys(fieldErrors).length > 0) return { completed: false, fieldErrors, message: null }

  // 3. 신청을 보낸다. 비밀번호 확인 값은 보내지 않는다(API.md 3.1 6번)
  try {
    await signup({ name, username, password })
    return { completed: true }
  } catch (error) {
    if (!(error instanceof ApiError)) throw error
    // 4. 칸에 연결할 수 있는 오류는 칸 아래에, 나머지(가입 잠시 중단 등)는 폼 위에 보인다
    const serverErrors = toFieldErrors(error.fieldErrors)
    if (error.errorCode === 'USERNAME_ALREADY_EXISTS') serverErrors.username = errorMessage(error)
    const hasFieldError = Object.keys(serverErrors).length > 0
    return { completed: false, fieldErrors: serverErrors, message: hasFieldError ? null : errorMessage(error) }
  }
}
