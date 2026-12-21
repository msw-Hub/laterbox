import { redirect } from 'react-router'
import { loginPath } from '../lib/safeNextPath'
import type { CommonResponse, FieldError, ProblemDetail } from './types'

// 모든 화면이 API를 부를 때 거치는 fetch 공통부다(frontend.md 5절).
// 성공 응답(CommonResponse)을 풀어 주고, 실패는 ApiError로 던지고, CSRF 헤더와 401 이동을 맡는다.

const CSRF_COOKIE_NAME = 'XSRF-TOKEN' // 서버가 내려 주는 쿠키 이름(API.md 2장)
const CSRF_HEADER_NAME = 'X-XSRF-TOKEN' // 변경 요청에 실어 보내는 헤더 이름(API.md 2장)
const SAFE_METHODS = ['GET', 'HEAD', 'OPTIONS']

export type HttpMethod = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'

/** API가 돌려준 오류. 화면은 status 숫자가 아니라 errorCode로 안내 문구를 고른다. */
export class ApiError extends Error {
  status: number // HTTP 상태 코드(연결 실패는 0)
  errorCode: string // 서버가 정한 오류 이름(API.md 6장)
  fieldErrors: FieldError[] // 입력칸별 오류, 없으면 빈 배열
  dailyLimit?: number // 하루 저장 한도 초과 때만 오는 한도 값

  constructor(status: number, errorCode: string, message: string, extra?: Partial<ProblemDetail>) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.errorCode = errorCode
    this.fieldErrors = extra?.fieldErrors ?? []
    this.dailyLimit = extra?.dailyLimit
  }
}

export interface ApiResult<T> {
  data: T
  status: number // 글 저장처럼 상태 코드로 동작이 갈리는 요청(202 새 글, 200 이미 저장)을 구분할 때 쓴다
}

export interface RequestOptions {
  method?: HttpMethod
  body?: unknown // 있으면 JSON으로 보낸다
  signal?: AbortSignal // loader의 request.signal을 넘겨 화면을 옮기면 요청이 취소되게 한다
  allowUnauthorized?: boolean // true면 401 UNAUTHORIZED에도 로그인 화면으로 보내지 않고 오류로 던진다
}

/** document.cookie에서 CSRF 토큰 값을 꺼낸다. 없으면 null. */
export function readCsrfToken(cookieString: string | undefined = globalThis.document?.cookie): string | null {
  if (!cookieString) return null
  for (const part of cookieString.split(';')) {
    const [rawName, ...rest] = part.trim().split('=')
    if (rawName === CSRF_COOKIE_NAME) {
      return decodeURIComponent(rest.join('='))
    }
  }
  return null
}

let csrfRequested = false // 앱을 연 뒤 토큰을 한 번이라도 받았는지
let sessionActive = false // 이 화면이 로그인된 세션을 확인했는지(만료 안내를 보일지 정하는 데 쓴다)

/** 로그인한 세션을 확인했거나(me 성공, 로그인) 잃었을 때(로그아웃, me 401) 알린다. */
export function setSessionActive(active: boolean): void {
  sessionActive = active
}

/** GET /api/auth/csrf를 불러 새 XSRF-TOKEN 쿠키를 받는다. 로그인·데모 로그인·로그아웃 직후에도 부른다. */
export async function refreshCsrf(signal?: AbortSignal): Promise<void> {
  await apiRequest<null>('/api/auth/csrf', { signal, allowUnauthorized: true })
  csrfRequested = true
}

/** 앱을 처음 열 때 한 번만 토큰을 받는다(로그인·회원가입 화면 포함). */
export async function ensureCsrf(signal?: AbortSignal): Promise<void> {
  if (!csrfRequested) await refreshCsrf(signal)
}

/** 응답 본문을 JSON으로 읽는다. 본문이 없거나 JSON이 아니면 null. */
async function readJson(response: Response): Promise<unknown> {
  const text = await response.text()
  if (!text) return null
  try {
    return JSON.parse(text)
  } catch {
    return null
  }
}

/** API를 부르고 성공이면 { data, status }를 돌려준다. 실패는 ApiError로 던지고, 로그인이 풀렸으면 로그인 화면으로 보낸다. */
export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<ApiResult<T>> {
  const method = options.method ?? 'GET'
  const headers: Record<string, string> = { Accept: 'application/json' }

  // 1. 변경 요청은 CSRF 토큰 헤더를 붙인다. 쿠키가 없으면 먼저 받아 온다
  //    (헤더 없이 보내면 서버가 403 CSRF_INVALID로 막는다. SEC-04)
  if (!SAFE_METHODS.includes(method)) {
    let token = readCsrfToken()
    if (!token) {
      await refreshCsrf(options.signal)
      token = readCsrfToken()
    }
    if (token) headers[CSRF_HEADER_NAME] = token
  }

  // 2. 본문이 있으면 JSON으로 보낸다
  let body: string | undefined
  if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json'
    body = JSON.stringify(options.body)
  }

  // 3. 요청을 보낸다. 같은 출처일 때만 쿠키를 보낸다(API.md 1.5). 연결 실패는 오류로 바꾼다
  let response: Response
  try {
    response = await fetch(path, { method, headers, body, signal: options.signal, credentials: 'same-origin' })
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') throw error
    throw new ApiError(0, 'NETWORK_ERROR', '서버에 연결하지 못했습니다.')
  }

  // 4. 성공이면 CommonResponse의 data를 꺼내 돌려준다
  const json = await readJson(response)
  if (response.ok) {
    const data = (json as CommonResponse<T> | null)?.data ?? null
    return { data: data as T, status: response.status }
  }

  // 5. 실패는 ProblemDetail의 errorCode 등을 담아 던진다. JSON이 아니면(프록시 오류 등) 상태 코드로만 만든다
  const problem = (json ?? {}) as Partial<ProblemDetail>
  const errorCode = problem.errorCode ?? 'UNKNOWN_ERROR'

  // 6. 로그인이 풀렸으면(401 UNAUTHORIZED) 로그인 화면으로 보낸다.
  //    로그인 실패(401 INVALID_CREDENTIALS)는 errorCode가 달라 여기에 걸리지 않는다
  if (response.status === 401 && errorCode === 'UNAUTHORIZED' && !options.allowUnauthorized) {
    // 로그인했던 세션이 끝난 경우에만 만료 안내를 붙인다. 처음부터 로그인하지 않았다면 안내 없이 로그인 화면으로 보낸다
    // (첫 화면에서는 목록 loader의 401과 최상위 loader의 이동이 동시에 일어나므로, 이 구분이 없으면 안내가 잘못 붙는다)
    // 로그인 뒤 보던 화면으로 돌아오도록 지금 경로를 next로 붙인다(Task 107). 브라우저가 아닌 곳(테스트)에서는 붙이지 않는다
    const current = typeof window === 'undefined' ? '/' : window.location.pathname + window.location.search
    const origin = typeof window === 'undefined' ? 'http://localhost' : window.location.origin
    throw redirect(loginPath(current, origin, sessionActive))
  }
  throw new ApiError(response.status, errorCode, problem.detail ?? '요청을 처리하지 못했습니다.', problem)
}
