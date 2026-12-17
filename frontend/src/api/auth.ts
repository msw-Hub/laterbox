import { ApiError, apiRequest, refreshCsrf, setSessionActive } from './client'
import type { CurrentUser, SignupRequest, SignupResponse } from './types'

/** 로그인한 사용자를 조회한다. 로그인 전(401)이면 null이다. 로그인·회원가입 화면이 이동 없이 보이게 401을 오류로 두지 않는다. */
export async function fetchCurrentUser(signal?: AbortSignal): Promise<CurrentUser | null> {
  try {
    const { data } = await apiRequest<CurrentUser>('/api/auth/me', { signal, allowUnauthorized: true })
    setSessionActive(true)
    return data
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) {
      setSessionActive(false)
      return null
    }
    throw error
  }
}

/** 로그아웃하고 새 CSRF 토큰을 받는다(로그아웃이 기존 토큰을 지우므로, API.md 2장). 이미 세션이 없어도(401) 로그아웃된 것으로 본다. */
export async function logout(): Promise<void> {
  try {
    await apiRequest<null>('/api/auth/logout', { method: 'POST', allowUnauthorized: true })
  } catch (error) {
    if (!(error instanceof ApiError && error.status === 401)) throw error
  }
  setSessionActive(false)
  await refreshCsrf()
}

/** 아이디·비밀번호로 로그인하고 새 CSRF 토큰을 받는다(로그인이 기존 토큰을 지우므로, API.md 2장). 실패는 ApiError로 던진다. */
export async function login(username: string, password: string): Promise<CurrentUser> {
  const { data } = await apiRequest<CurrentUser>('/api/auth/login', {
    method: 'POST',
    body: { username, password },
    allowUnauthorized: true, // 401 INVALID_CREDENTIALS는 로그인 실패 안내로 보여 준다
  })
  setSessionActive(true)
  await refreshCsrf()
  return data
}

/** 읽기 전용 데모 계정으로 로그인하고 새 CSRF 토큰을 받는다. */
export async function demoLogin(): Promise<CurrentUser> {
  const { data } = await apiRequest<CurrentUser>('/api/auth/demo', { method: 'POST', allowUnauthorized: true })
  setSessionActive(true)
  await refreshCsrf()
  return data
}

/** 가입을 신청한다. 승인 대기 상태로 만들어질 뿐 로그인되지 않는다(세션이 없어 CSRF 토큰도 그대로다). */
export async function signup(input: SignupRequest): Promise<SignupResponse> {
  const { data } = await apiRequest<SignupResponse>('/api/auth/signup', { method: 'POST', body: input })
  return data
}
