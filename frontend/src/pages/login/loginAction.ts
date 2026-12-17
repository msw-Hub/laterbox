import { redirect } from 'react-router'
import type { ActionFunctionArgs } from 'react-router'
import { demoLogin, login } from '../../api/auth'
import { ApiError } from '../../api/client'
import { errorMessage } from '../../lib/errorMessages'

export interface LoginActionResult {
  intent: 'login' | 'demo' // 어느 버튼으로 시도했는지. 아이디·비밀번호 칸과 안내를 연결할지 고르는 기준
  errorCode: string // 화면이 안내 종류(실패, 승인 대기, 이용 중지)를 고르는 기준
  message: string
}

/** 로그인 화면의 폼 제출을 처리한다. intent가 demo면 데모 로그인, 아니면 아이디·비밀번호 로그인. 성공하면 목록으로 보낸다. */
export async function loginAction({ request }: ActionFunctionArgs): Promise<LoginActionResult | Response> {
  // 1. 폼 값을 읽는다. 비밀번호는 앞뒤 공백을 자르지 않고 그대로 보낸다(API.md 3.1 3번)
  const form = await request.formData()
  const intent = form.get('intent')

  // 2. 로그인을 시도한다. 성공하면 최상위 loader가 다시 확인하도록 목록으로 이동한다
  try {
    if (intent === 'demo') {
      await demoLogin()
    } else {
      await login(String(form.get('username') ?? ''), String(form.get('password') ?? ''))
    }
    return redirect('/')
  } catch (error) {
    // 3. 예상 가능한 실패는 안내 문구로 돌려준다. 그 밖의 오류는 오류 화면으로 넘긴다
    if (error instanceof ApiError) {
      return { intent: intent === 'demo' ? 'demo' : 'login', errorCode: error.errorCode, message: errorMessage(error) }
    }
    throw error
  }
}
