import { ApiError, apiRequest, refreshCsrf } from './client'
import type { CurrentUser } from './types'

/** 로그인한 사용자를 조회한다. 로그인 전(401)이면 null이다. 로그인·회원가입 화면이 이동 없이 보이게 401을 오류로 두지 않는다. */
export async function fetchCurrentUser(signal?: AbortSignal): Promise<CurrentUser | null> {
  try {
    const { data } = await apiRequest<CurrentUser>('/api/auth/me', { signal, allowUnauthorized: true })
    return data
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return null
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
  await refreshCsrf()
}
