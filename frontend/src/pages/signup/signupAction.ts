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

// 아래 규칙과 문구는 서버(SignupRequest, PasswordRule)와 같게 둔다. 규칙을 바꾸면 양쪽을 함께 고친다
const NAME_MAX_LENGTH = 50
const USERNAME_PATTERN = /^[a-z0-9_-]{4,32}$/
const PASSWORD_MIN_LENGTH = 10
const PASSWORD_MAX_BYTES = 72 // BCrypt가 쓰는 최대 길이 (UTF-8 바이트)

/** 서버로 보내기 전에 입력 규칙을 검사한다. 잘못된 신청이 요청 횟수에 세어지지 않게 하기 위한 것이고, 최종 검사는 서버가 한다. */
export function validateSignup(name: string, username: string, password: string, passwordConfirm: string): SignupFieldErrors {
  const errors: SignupFieldErrors = {}
  const trimmedName = name.trim() // 서버도 앞뒤 공백을 지운 값으로 검사한다

  if (!trimmedName) errors.name = '이름을 입력해 주세요.'
  else if (trimmedName.length > NAME_MAX_LENGTH) errors.name = '이름은 50자 이하로 입력해 주세요.'

  if (!username) errors.username = '아이디를 입력해 주세요.'
  else if (!USERNAME_PATTERN.test(username)) errors.username = '아이디는 영문 소문자, 숫자, _, - 로 4~32자를 입력해 주세요.'

  if (!password) errors.password = '비밀번호를 입력해 주세요.'
  else if (password.length < PASSWORD_MIN_LENGTH) errors.password = '비밀번호는 10자 이상 입력해 주세요.'
  else if (new TextEncoder().encode(password).length > PASSWORD_MAX_BYTES)
    errors.password = '비밀번호는 72바이트 이하로 입력해 주세요. 한글은 한 글자가 3바이트입니다.'

  if (password !== passwordConfirm) errors.passwordConfirm = '비밀번호가 서로 일치하지 않습니다.'
  return errors
}

/** 가입 신청 폼 제출을 처리한다. 성공해도 로그인되지 않으므로 이동하지 않고 완료 표시를 돌려준다. */
export async function signupAction({ request }: ActionFunctionArgs): Promise<SignupActionResult> {
  // 1. 폼 값을 읽는다. 비밀번호는 결과에 담지 않아 화면 상태에 남지 않는다
  const form = await request.formData()
  const name = String(form.get('name') ?? '')
  const username = String(form.get('username') ?? '')
  const password = String(form.get('password') ?? '')
  const passwordConfirm = String(form.get('passwordConfirm') ?? '')

  // 2. 서버와 같은 규칙으로 먼저 거른다
  const fieldErrors = validateSignup(name, username, password, passwordConfirm)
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
