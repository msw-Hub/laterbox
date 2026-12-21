import { afterEach, describe, expect, it, vi } from 'vitest'
import { loginAction } from './loginAction'

const user = { id: 1, username: 'u', name: 'n', role: 'MEMBER', dailySaveLimit: 20 }

function jsonResponse(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

/** 폼을 담은 요청으로 loginAction을 부른다. */
function run(fields: Record<string, string>) {
  const body = new URLSearchParams(fields)
  const request = new Request('http://localhost/login', { method: 'POST', body })
  return loginAction({ request, params: {}, context: undefined } as never)
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('loginAction', () => {
  // 막는 사고: 로그인 뒤 새 CSRF 토큰을 받지 않아 다음 변경 요청이 403으로 막힘(API.md 2장)
  it('성공하면 새 CSRF 토큰을 받고 목록으로 보낸다', async () => {
    vi.stubGlobal('document', { cookie: 'XSRF-TOKEN=t' })
    const fetchMock = vi.fn().mockImplementation((path: string) =>
      Promise.resolve(path === '/api/auth/csrf' ? jsonResponse(200, { data: null }) : jsonResponse(200, { data: user })),
    )
    vi.stubGlobal('fetch', fetchMock)

    const result = await run({ intent: 'login', username: 'u', password: ' p ' })

    expect((result as Response).headers.get('Location')).toBe('/')
    expect(fetchMock.mock.calls.map((call) => call[0])).toEqual(['/api/auth/login', '/api/auth/csrf'])
    // 비밀번호 앞뒤 공백을 자르지 않고 보낸다
    expect((fetchMock.mock.calls[0][1] as RequestInit).body).toBe('{"username":"u","password":" p "}')
  })

  // 막는 사고: 로그인 실패가 로그인 화면 이동으로 처리돼 안내가 사라지거나, 승인 대기 문구가 바뀜
  it('승인 대기·로그인 실패는 이동하지 않고 errorCode와 안내 문구를 돌려준다', async () => {
    vi.stubGlobal('document', { cookie: 'XSRF-TOKEN=t' })
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(403, { status: 403, errorCode: 'ACCOUNT_PENDING' })))
    expect(await run({ intent: 'login', username: 'u', password: 'p' })).toEqual({
      intent: 'login',
      errorCode: 'ACCOUNT_PENDING',
      message: '관리자 승인을 기다리는 계정입니다. 승인된 뒤 로그인할 수 있습니다.',
    })
  })

  // 막는 사고: 데모가 저장 주소로 돌아가 저장 창을 보거나, 회원이 로그인 뒤 저장하려던 주소를 잃음(Task 107)
  it.each([
    [{ intent: 'login', username: 'u', password: 'p', next: '/save?url=https%3A%2F%2Fa.example' }, '/save?url=https%3A%2F%2Fa.example'],
    [{ intent: 'login', username: 'u', password: 'p', next: '//evil.example' }, '/'],
    [{ intent: 'demo', next: '/save?url=https%3A%2F%2Fa.example' }, '/'],
  ])('로그인 뒤 검사한 next로 보내고, 데모와 사이트 밖 값은 목록으로 보낸다 %#', async (fields: Record<string, string>, expected) => {
    vi.stubGlobal('document', { cookie: 'XSRF-TOKEN=t' })
    const fetchMock = vi.fn().mockImplementation(() => Promise.resolve(jsonResponse(200, { data: user })))
    vi.stubGlobal('fetch', fetchMock)
    const result = await run(fields)
    expect((result as Response).headers.get('Location')).toBe(expected)
    if (fields.intent === 'demo') expect(fetchMock.mock.calls[0][0]).toBe('/api/auth/demo')
  })
})
