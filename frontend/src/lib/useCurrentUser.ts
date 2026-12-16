import { useRouteLoaderData } from 'react-router'
import type { CurrentUser } from '../api/types'

/** 최상위 loader(/api/auth/me 결과)에서 로그인한 사용자를 꺼낸다. 보호된 화면에서만 쓴다(로그인 전이면 loader가 이미 로그인 화면으로 보냈다). */
export function useCurrentUser(): CurrentUser {
  const data = useRouteLoaderData('root') as { user: CurrentUser | null }
  if (!data.user) throw new Error('로그인한 사용자 정보가 없습니다.')
  return data.user
}
