import { redirect } from 'react-router'
import { logout } from '../api/auth'
import { ApiError } from '../api/client'
import { errorMessage } from '../lib/errorMessages'

/** 로그아웃 요청을 처리하고 로그인 화면으로 보낸다(사용자가 직접 한 것이라 만료 안내를 붙이지 않는다). 실패하면 머리글에 안내를 띄울 문구를 돌려준다(SCREENS 로그아웃 행 "오류 안내"). */
export async function logoutAction() {
  // 1. 로그아웃을 요청한다. 세션이 이미 없으면(401) logout()이 성공으로 본다
  try {
    await logout()
  } catch (error) {
    // 2. CSRF 만료·서버 오류·연결 실패는 전체 오류 화면 대신 머리글 안내로 보여 준다
    if (error instanceof ApiError) return { message: errorMessage(error) }
    throw error
  }
  // 3. 성공하면 로그인 화면으로 보낸다
  return redirect('/login')
}
