import { describe, expect, it } from 'vitest'
import { loginPath, safeNextPath } from './safeNextPath'

const ORIGIN = 'https://laterbox.example'

describe('safeNextPath', () => {
  // 막는 사고: 로그인 뒤 저장하려던 화면이나 보던 글로 돌아오지 못함(FR-17)
  it.each([
    ['/save?url=https%3A%2F%2Fnews.hada.io%2Ftopic%3Fid%3D1', '/save?url=https%3A%2F%2Fnews.hada.io%2Ftopic%3Fid%3D1'],
    ['/articles/5', '/articles/5'],
    ['/?q=java&page=2', '/?q=java&page=2'],
    ['/admin', '/admin'],
  ])('사이트 안 경로 %s 는 따라간다', (raw, expected) => {
    expect(safeNextPath(raw, ORIGIN)).toBe(expected)
  })

  // 막는 사고: 진짜 로그인 화면에서 로그인한 뒤 가짜 사이트로 보내져 비밀번호를 다시 입력함(오픈 리다이렉트)
  it.each([
    ['https://evil.example'],        // 다른 사이트 주소
    ['//evil.example'],              // 브라우저가 다른 사이트로 읽는 주소
    ['/\\evil.example'],             // 역슬래시를 / 로 읽음
    ['\\\\evil.example'],
    ['/\n/evil.example'],            // 줄바꿈을 지우면 //evil.example
    ['/\t/evil.example'],
    [' /articles/5'],                // 앞 공백
    ['javascript:alert(1)'],
    ['articles/5'],                  // / 로 시작하지 않음
    [''],
    [null],
  ])('사이트 밖이나 이상한 값 %j 는 따라가지 않는다', (raw) => {
    expect(safeNextPath(raw, ORIGIN)).toBeNull()
  })

  // 막는 사고: 로그인 뒤 다시 로그인 화면으로 가서 같은 화면이 반복됨
  it.each([['/login'], ['/login?expired=1'], ['/Login/'], ['/signup?next=%2Fadmin'], ['/logout']])(
    '로그인 관련 화면 %s 로는 돌아가지 않는다',
    (raw) => {
      expect(safeNextPath(raw, ORIGIN)).toBeNull()
    },
  )

  // 막는 사고: 아주 긴 값으로 주소가 비정상적으로 커짐
  it('2048자를 넘는 값은 버린다', () => {
    expect(safeNextPath('/' + 'a'.repeat(2048), ORIGIN)).toBeNull()
    expect(safeNextPath('/' + 'a'.repeat(2047), ORIGIN)).toBe('/' + 'a'.repeat(2047))
  })

  // 막는 사고: 한 번 더 풀어 원래 저장 주소의 %26(&)·%25(%)가 깨짐
  it('인코딩된 값을 다시 풀지 않는다', () => {
    const raw = '/save?url=https%3A%2F%2Fa.example%2F%3Fx%3D1%26y%3D100%2525'
    expect(safeNextPath(raw, ORIGIN)).toBe(raw)
  })
})

describe('loginPath', () => {
  it('보던 경로를 next로 붙이고, 만료면 expired도 붙인다', () => {
    expect(loginPath('/articles/5', ORIGIN, true)).toBe('/login?expired=1&next=%2Farticles%2F5')
    expect(loginPath('/save?url=https%3A%2F%2Fa.example', ORIGIN, false)).toBe(
      '/login?next=%2Fsave%3Furl%3Dhttps%253A%252F%252Fa.example',
    )
  })

  it('목록이나 로그인 화면에서는 next를 붙이지 않는다', () => {
    expect(loginPath('/', ORIGIN, false)).toBe('/login')
    expect(loginPath('/login?expired=1', ORIGIN, true)).toBe('/login?expired=1')
  })

  // 막는 사고: 로그인 화면 주소를 만들고 읽는 과정에서 저장 주소가 바뀜(두 번 인코딩·두 번 디코딩)
  it('만든 주소를 읽으면 원래 경로가 그대로 나온다', () => {
    const original = '/save?url=https%3A%2F%2Fa.example%2F%EA%B8%80%3Fx%3D1%26y%3D2'
    const built = new URL(loginPath(original, ORIGIN, false), ORIGIN)
    expect(safeNextPath(built.searchParams.get('next'), ORIGIN)).toBe(original)
  })
})
