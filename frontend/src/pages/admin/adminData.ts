import type { ActionFunctionArgs, LoaderFunctionArgs } from 'react-router'
import { ApiError } from '../../api/client'
import { changeMember, fetchMembers } from '../../api/members'
import type { MemberAction } from '../../api/members'
import type { MemberListData } from '../../api/types'
import { errorMessage } from '../../lib/errorMessages'

export type AdminLoaderData =
  | ({ status: 'ok' } & MemberListData)
  | { status: 'forbidden' } // 회원·데모가 열었다. 서버가 403으로 막아 회원 정보는 내려오지 않는다(SEC-09)
  | { status: 'error' }

export interface AdminActionResult {
  ok: boolean
  message: string // 화면 위쪽에 보이는 처리 결과 또는 실패 안내
}

// 이유를 따로 알려 줄 오류. 나머지는 화면 필드표 7.3의 처리 실패 문구를 쓴다
const SPECIFIC_ERRORS = ['MEMBER_NOT_FOUND', 'INVALID_MEMBER_STATUS', 'MEMBER_NOT_MANAGEABLE', 'ADMIN_REQUIRED', 'CSRF_INVALID']

const FAILED_MESSAGE = '요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요.'

const DONE_MESSAGES: Record<MemberAction, string> = {
  approve: '님의 가입 신청을 승인했습니다.',
  reject: '님의 가입 신청을 거절하고 신청 정보를 지웠습니다.',
  suspend: '님의 이용을 중지했습니다. 해당 계정은 바로 로그아웃됩니다.',
  restore: '님의 이용을 다시 허용했습니다.',
}

/** 회원 관리 loader: 회원 목록을 불러온다. 관리자인지는 서버 응답으로 판단한다. */
export async function adminLoader({ request }: LoaderFunctionArgs): Promise<AdminLoaderData> {
  try {
    return { status: 'ok', ...(await fetchMembers(request.signal)) }
  } catch (error) {
    // 예상 가능한 API 오류는 화면 안의 안내로 보인다. 로그인 이동(redirect)과 취소는 그대로 던진다
    if (error instanceof ApiError) return { status: error.errorCode === 'ADMIN_REQUIRED' ? 'forbidden' : 'error' }
    throw error
  }
}

/** 회원 관리 action: 회원 한 명의 상태를 바꾼다. 끝나면 성공·실패 모두 loader가 다시 불려 목록이 서버와 맞춰진다. */
export async function adminAction({ request }: ActionFunctionArgs): Promise<AdminActionResult> {
  const form = await request.formData()
  const action = String(form.get('intent')) as MemberAction
  // 화면에 없는 값이면 요청을 보내지 않는다
  if (!Object.keys(DONE_MESSAGES).includes(action)) {
    return { ok: false, message: FAILED_MESSAGE }
  }
  try {
    await changeMember(String(form.get('memberId') ?? ''), action)
  } catch (error) {
    if (!(error instanceof ApiError)) throw error
    const message = SPECIFIC_ERRORS.includes(error.errorCode)
      ? errorMessage(error)
      : FAILED_MESSAGE
    return { ok: false, message }
  }
  // 거절은 응답에 회원 정보가 없어 화면이 보낸 이름·아이디로 안내를 만든다
  return { ok: true, message: `${String(form.get('name'))}(${String(form.get('username'))})${DONE_MESSAGES[action]}` }
}
