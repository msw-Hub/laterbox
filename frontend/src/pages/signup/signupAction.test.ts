import { afterEach, describe, expect, it, vi } from 'vitest'
import { signupAction, validateSignup } from './signupAction'

const valid = { name: '가', username: 'user1', password: 'p'.repeat(10), passwordConfirm: 'p'.repeat(10) }

/** 폼을 담은 요청으로 signupAction을 부른다. */
function run(fields: Record<string, string>) {
  const body = new URLSearchParams(fields)
  const request = new Request('http://localhost/signup', { method: 'POST', body })
  return signupAction({ request, params: {}, context: undefined } as never)
}

/** CSRF 쿠키와 서버 응답을 흉내 낸다. */
function stubServer(status: number, body: unknown) {
  vi.stubGlobal('document', { cookie: 'XSRF-TOKEN=t' })
  const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify(body), { status }))
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('signupAction', () => {
  // 막는 사고: 비밀번호 확인 값이 서버로 나가거나, 가입 뒤 로그인된 것처럼 이동함
  it('비밀번호 확인은 보내지 않고 완료 표시를 돌려준다', async () => {
    const fetchMock = stubServer(201, { data: { username: 'user1', status: 'PENDING' } })
    expect(await run(valid)).toEqual({ completed: true })
    expect((fetchMock.mock.calls[0][1] as RequestInit).body).toBe('{"name":"가","username":"user1","password":"pppppppppp"}')
  })

  // 막는 사고: 확인이 틀린 비밀번호로 가입되거나, 횟수 제한에 세어지는 빈 요청을 보냄
  it('빈 칸·확인 불일치는 요청을 보내지 않는다', async () => {
    const fetchMock = stubServer(201, {})
    const result = await run({ ...valid, name: '  ', passwordConfirm: 'q' })
    expect(result).toMatchObject({ completed: false, fieldErrors: { name: expect.any(String), passwordConfirm: expect.any(String) } })
    expect(fetchMock).not.toHaveBeenCalled()
  })

  // 막는 사고: 중복 아이디·가입 중단 안내가 엉뚱한 자리에 나오거나 사라짐
  it('중복 아이디는 아이디 칸에, 가입 중단은 폼 위에 안내한다', async () => {
    stubServer(409, { status: 409, errorCode: 'USERNAME_ALREADY_EXISTS' })
    expect(await run(valid)).toMatchObject({ fieldErrors: { username: expect.stringContaining('이미 사용 중') }, message: null })
    stubServer(429, { status: 429, errorCode: 'SIGNUP_TEMPORARILY_UNAVAILABLE' })
    expect(await run(valid)).toMatchObject({ fieldErrors: {}, message: expect.stringContaining('가입 신청이 많아') })
  })

  // 막는 사고: 화면 규칙이 서버와 어긋나 맞는 신청을 막거나, 틀린 신청이 요청 횟수에 세어짐
  it.each([
    ['이름 50자', 'name', '가'.repeat(50), true],
    ['이름 51자', 'name', '가'.repeat(51), false],
    ['아이디 4자', 'username', 'a_-1', true],
    ['아이디 3자', 'username', 'abc', false],
    ['아이디 33자', 'username', 'a'.repeat(33), false],
    ['아이디 대문자', 'username', 'User1', false],
    ['비밀번호 9자', 'password', 'p'.repeat(9), false],
    ['비밀번호 72바이트', 'password', '가'.repeat(24), true],
    ['비밀번호 75바이트', 'password', '가'.repeat(25), false],
  ])('%s', (_, field, value, allowed) => {
    const input = { ...valid, [field]: value }
    if (field === 'password') input.passwordConfirm = value
    const errors = validateSignup(input.name, input.username, input.password, input.passwordConfirm)
    expect(Object.keys(errors)).toEqual(allowed ? [] : [field])
  })
})
