import { apiRequest } from './client'
import type { MemberListData } from './types'

// 회원 관리 API(docs/API.md 3.3, 관리자 전용). 관리자·데모 계정은 서버가 목록에서 빼고, 다른 역할의 호출은 서버가 403으로 막는다

export type MemberAction = 'approve' | 'reject' | 'suspend' | 'restore'

/** 승인 대기 신청과 회원 목록을 조회한다. */
export async function fetchMembers(signal?: AbortSignal): Promise<MemberListData> {
  const { data } = await apiRequest<MemberListData>('/api/admin/members', { signal })
  return data
}

/** 가입 승인·거절, 이용 중지, 다시 허용을 요청한다. CSRF 헤더는 공통부가 붙인다. */
export async function changeMember(memberId: string, action: MemberAction): Promise<void> {
  await apiRequest<unknown>(`/api/admin/members/${encodeURIComponent(memberId)}/${action}`, { method: 'POST' })
}
