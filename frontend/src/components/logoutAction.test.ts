import { afterEach, describe, expect, it, vi } from 'vitest'
import { logoutAction } from './logoutAction'

function jsonResponse(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('logoutAction', () => {
  // 막는 사고: 로그아웃 버튼 한 번의 실패(CSRF 만료·서버 오류)로 화면 전체가 오류 화면으로 바뀜(SCREENS 로그아웃 행 "오류 안내")
  it('로그아웃이 실패하면 이동하지 않고 머리글에 보일 안내 문구를 돌려준다', async () => {
    vi.stubGlobal('document', { cookie: 'XSRF-TOKEN=t' })
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(500, { status: 500, errorCode: 'INTERNAL_ERROR' })))

    const result = await logoutAction()

    expect(result).not.toBeInstanceOf(Response)
    expect(result).toHaveProperty('message')
  })
})
