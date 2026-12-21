import { afterEach, describe, expect, it, vi } from 'vitest'
import { ApiError, apiRequest, readCsrfToken, setSessionActive } from './client'

/** 가짜 fetch 응답을 만든다. body가 undefined면 본문 없는 응답이다. */
function jsonResponse(status: number, body?: unknown): Response {
  return new Response(body === undefined ? null : JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('readCsrfToken', () => {
  // 막는 사고: 쿠키에서 토큰을 못 읽어 모든 변경 요청이 403 CSRF_INVALID로 막힘
  it('여러 쿠키 중에서 XSRF-TOKEN 값만 꺼내 디코딩한다', () => {
    expect(readCsrfToken('a=1; XSRF-TOKEN=abc%3D%3D; b=2')).toBe('abc==')
  })

  it('쿠키가 없으면 null이다', () => {
    expect(readCsrfToken('a=1')).toBeNull()
    expect(readCsrfToken('')).toBeNull()
  })
})

describe('apiRequest', () => {
  // 막는 사고: CommonResponse를 안 풀어 화면이 data 한 겹을 더 만지게 됨
  it('성공이면 data와 상태 코드를 돌려준다', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(202, { data: { id: 7 } })))
    await expect(apiRequest('/api/articles')).resolves.toEqual({ data: { id: 7 }, status: 202 })
  })

  // 막는 사고: 오류 응답의 errorCode·fieldErrors·dailyLimit이 사라져 안내 문구를 못 고름
  it('실패하면 errorCode, fieldErrors, dailyLimit을 담은 ApiError를 던진다', async () => {
    const problem = {
      status: 429,
      detail: '한도 초과',
      errorCode: 'DAILY_SAVE_LIMIT_EXCEEDED',
      fieldErrors: [{ field: 'url', message: '문제' }],
      dailyLimit: 20,
    }
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(429, problem)))
    const error = await apiRequest('/api/articles').catch((e: unknown) => e)
    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({ status: 429, errorCode: 'DAILY_SAVE_LIMIT_EXCEEDED', dailyLimit: 20 })
    expect((error as ApiError).fieldErrors).toEqual(problem.fieldErrors)
  })

  // 막는 사고: 프록시 오류처럼 JSON이 아닌 응답에서 화면이 깨짐
  it('JSON이 아닌 오류 응답도 ApiError로 바꾼다', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('Bad Gateway', { status: 502 })))
    await expect(apiRequest('/api/articles')).rejects.toMatchObject({ status: 502, errorCode: 'UNKNOWN_ERROR' })
  })

  it('연결에 실패하면 NETWORK_ERROR로 던진다', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))
    await expect(apiRequest('/api/articles')).rejects.toMatchObject({ status: 0, errorCode: 'NETWORK_ERROR' })
  })

  // 막는 사고: 변경 요청에 CSRF 헤더가 빠져 서버가 막음
  it('변경 요청에는 쿠키의 토큰을 X-XSRF-TOKEN 헤더로 보내고, 조회에는 보내지 않는다', async () => {
    const fetchMock = vi.fn().mockImplementation(() => Promise.resolve(jsonResponse(200, { data: null })))
    vi.stubGlobal('fetch', fetchMock)
    vi.stubGlobal('document', { cookie: 'XSRF-TOKEN=token-1' })

    await apiRequest('/api/articles/1', { method: 'DELETE' })
    await apiRequest('/api/articles')

    const deleteInit = fetchMock.mock.calls[0][1] as RequestInit
    const getInit = fetchMock.mock.calls[1][1] as RequestInit
    expect((deleteInit.headers as Record<string, string>)['X-XSRF-TOKEN']).toBe('token-1')
    expect(deleteInit.credentials).toBe('same-origin')
    expect((getInit.headers as Record<string, string>)['X-XSRF-TOKEN']).toBeUndefined()
  })

  // 막는 사고: 쿠키가 없을 때(로그인 뒤 토큰이 지워진 직후) 헤더 없이 보내 403이 남
  it('토큰 쿠키가 없으면 변경 요청 전에 /api/auth/csrf로 먼저 받아 온다', async () => {
    const doc = { cookie: '' }
    const fetchMock = vi.fn().mockImplementation((path: string) => {
      if (path === '/api/auth/csrf') doc.cookie = 'XSRF-TOKEN=fresh'
      return Promise.resolve(jsonResponse(200, { data: null }))
    })
    vi.stubGlobal('fetch', fetchMock)
    vi.stubGlobal('document', doc)

    await apiRequest('/api/auth/logout', { method: 'POST' })

    expect(fetchMock.mock.calls[0][0]).toBe('/api/auth/csrf')
    const logoutInit = fetchMock.mock.calls[1][1] as RequestInit
    expect((logoutInit.headers as Record<string, string>)['X-XSRF-TOKEN']).toBe('fresh')
  })

  it('본문은 JSON으로 보낸다', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(200, { data: null }))
    vi.stubGlobal('fetch', fetchMock)
    vi.stubGlobal('document', { cookie: 'XSRF-TOKEN=t' })

    await apiRequest('/api/auth/login', { method: 'POST', body: { username: 'u', password: 'p' } })

    const init = fetchMock.mock.calls[0][1] as RequestInit
    expect(init.body).toBe('{"username":"u","password":"p"}')
    expect((init.headers as Record<string, string>)['Content-Type']).toBe('application/json')
  })

  // 막는 사고: 세션이 끝났는데 화면이 그대로 남거나, 로그인 실패까지 로그인 화면으로 보내 오류 안내가 사라짐
  it('로그인했던 세션이 끝나 401 UNAUTHORIZED를 받으면 만료 안내를 붙여 로그인 화면으로 보낸다', async () => {
    setSessionActive(true)
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(401, { status: 401, errorCode: 'UNAUTHORIZED' })))
    const thrown = await apiRequest('/api/articles').catch((e: unknown) => e)
    expect(thrown).toBeInstanceOf(Response)
    expect((thrown as Response).headers.get('Location')).toBe('/login?expired=1')
  })

  // 막는 사고: 처음부터 로그인하지 않은 사람에게 "로그인이 필요합니다" 만료 안내가 잘못 붙음
  it('로그인한 적 없이 401을 받으면 안내 없이 로그인 화면으로 보낸다', async () => {
    setSessionActive(false)
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(401, { status: 401, errorCode: 'UNAUTHORIZED' })))
    const thrown = await apiRequest('/api/articles').catch((e: unknown) => e)
    expect((thrown as Response).headers.get('Location')).toBe('/login')
  })

  // 막는 사고: 로그인이 풀린 뒤 다시 로그인해도 보던 글로 돌아오지 못함(FR-17, Task 107)
  it('401로 로그인 화면에 보낼 때 지금 보던 경로를 next로 붙인다', async () => {
    setSessionActive(true)
    vi.stubGlobal('window', { location: { origin: 'http://localhost', pathname: '/articles/5', search: '?x=1' } })
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(401, { status: 401, errorCode: 'UNAUTHORIZED' })))
    const thrown = await apiRequest('/api/articles/5').catch((e: unknown) => e)
    expect((thrown as Response).headers.get('Location')).toBe('/login?expired=1&next=%2Farticles%2F5%3Fx%3D1')
  })

  it('401이어도 INVALID_CREDENTIALS(로그인 실패)는 이동하지 않고 ApiError로 던진다', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(401, { status: 401, errorCode: 'INVALID_CREDENTIALS' })))
    await expect(apiRequest('/api/auth/login')).rejects.toMatchObject({ errorCode: 'INVALID_CREDENTIALS' })
  })

  it('allowUnauthorized이면 401 UNAUTHORIZED도 ApiError로 던진다', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(401, { status: 401, errorCode: 'UNAUTHORIZED' })))
    await expect(apiRequest('/api/auth/me', { allowUnauthorized: true })).rejects.toMatchObject({
      status: 401,
      errorCode: 'UNAUTHORIZED',
    })
  })
})
