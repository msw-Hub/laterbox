// 로그인 뒤 돌아갈 곳(next). 로그인 화면 주소에 붙여 두었다가 로그인 뒤 이 사이트 안 경로일 때만 따라간다(Task 107, FR-17).
// 아무 값이나 따라가면 "진짜 로그인 화면 → 가짜 사이트" 로 보내는 오픈 리다이렉트가 되므로 이 파일의 검사를 반드시 거친다.
// 위험한 모양을 골라 막지 않고, 우리 코드가 만드는 화면(허용 목록)만 통과시킨다.
// 처음에는 "사이트 안 경로면 전부 허용"이었으나, 정리 전 글자만 검사해 "/.//evil.com"이 정리 뒤 "//evil.com"으로 빠져나간 것이
// PR #122 검수에서 드러나 허용 목록으로 바꿨다(개발자 결정 2026-12-21). 후보 비교와 결정 경위는 로컬 docs/CROSS-REVIEW-CASES.md 19번.

const MAX_NEXT_LENGTH = 2048 // 이보다 긴 값은 버린다. 저장 주소가 두 번 인코딩되면 길어지므로 상한을 둔다
// const AUTH_PATHS = ['/login', '/signup', '/logout'] // (허용 목록으로 바꾸기 전) 돌아가 봐야 다시 로그인 화면이 되는 곳
// 로그인 뒤 돌아갈 수 있는 화면(router.tsx의 보호된 화면). 정리한 경로가 이 중 하나와 정확히 같아야 한다.
// 새 화면을 만들면 여기에 더해야 그 화면으로 돌아온다. 빠뜨려도 목록으로 갈 뿐이다
const ALLOWED_PATHS = [/^\/$/, /^\/save$/, /^\/articles\/[1-9][0-9]{0,18}$/, /^\/admin$/]

/**
 * next 값을 검사해 허용한 화면이면 정리한 "경로+쿼리"를, 아니면 null을 돌려준다.
 * 예: "/save?url=https%3A%2F%2Fa.com" → 그대로, "//evil.com"·"/.//evil.com"·"https://evil.com"·"/login?expired=1" → null
 * raw는 URLSearchParams.get으로 한 번만 풀린 값이어야 한다. 여기서 다시 풀지 않는다(두 번 풀면 원래 주소가 깨지고 우회로가 생긴다).
 */
export function safeNextPath(raw: string | null, origin: string): string | null {
  // 1. 없거나 너무 길면 버린다
  if (!raw || raw.length > MAX_NEXT_LENGTH) return null

  // 2. 공백·제어 문자·역슬래시가 있으면 버린다. 브라우저는 주소의 탭·줄바꿈을 지우고 \ 를 / 로 읽어 "/\n/evil.com"이 "//evil.com"이 된다
  // eslint-disable-next-line no-control-regex -- 제어 문자를 찾아 거절하는 것이 목적이다
  if (/[\u0000- \u007f\\]/.test(raw)) return null

  // 3. "/"로 시작하는 경로만 받는다. "//evil.com"은 브라우저가 다른 사이트 주소로 읽는다
  if (!raw.startsWith('/') || raw.startsWith('//')) return null

  // 4. 주소로 풀어 봤을 때 이 사이트여야 한다(그 밖의 꼼수 막기)
  let url: URL
  try {
    url = new URL(raw, origin)
  } catch {
    return null
  }
  if (url.origin !== origin) return null

  // (허용 목록으로 바꾸기 전) 로그인·회원가입·로그아웃만 골라 막았다
  // const path = url.pathname.replace(/\/+$/, '').toLowerCase()
  // if (AUTH_PATHS.includes(path)) return null

  // 5. 정리한 뒤의 경로가 허용 목록과 정확히 같아야 한다. 정리 전 글자로 비교하면 "/save/..//evil.com"이 "/save"로 보여 빠져나간다
  if (!ALLOWED_PATHS.some((pattern) => pattern.test(url.pathname))) return null

  // 6. 이동에는 받은 글자가 아니라 정리하고 검사한 값만 쓴다. 조각(#)은 화면에 쓰지 않으므로 버린다
  return url.pathname + url.search
}

/**
 * 로그인 화면 주소를 만든다. 지금 경로가 돌아갈 만한 곳이면 next로 붙이고, 만료로 온 경우 expired=1을 붙인다.
 * 예: ("/articles/5", true) → "/login?expired=1&next=%2Farticles%2F5", ("/", false) → "/login"
 */
export function loginPath(currentPath: string, origin: string, expired: boolean): string {
  // 1. 붙일 값을 모은다. 목록("/")은 로그인 뒤 기본 이동이라 붙이지 않는다
  const params = new URLSearchParams()
  if (expired) params.set('expired', '1')
  const next = safeNextPath(currentPath, origin)
  if (next && next !== '/') params.set('next', next)

  // 2. 붙일 값이 없으면 로그인 화면만
  const query = params.toString()
  return query ? `/login?${query}` : '/login'
}
