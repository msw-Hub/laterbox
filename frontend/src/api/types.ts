// docs/API.md의 요청·응답 모양을 이름 그대로 옮긴 타입이다. 필드를 추측하거나 바꿔 쓰지 않는다.

// ---- 공통 (API.md 1장, 5.1) ----

/** 성공 응답 껍데기(API.md 1.2). */
export interface CommonResponse<T> {
  data: T
}

/** 입력칸별 검증 오류(API.md 1.3). */
export interface FieldError {
  field: string
  message: string
}

/** 오류 응답(ProblemDetail + errorCode, API.md 1.3). */
export interface ProblemDetail {
  type?: string
  title?: string
  status: number
  detail?: string
  errorCode: string
  fieldErrors?: FieldError[]
  dailyLimit?: number
}

export type Role = 'ADMIN' | 'MEMBER' | 'DEMO'
export type AccountStatus = 'PENDING' | 'APPROVED' | 'SUSPENDED'
export type ExtractStatus = 'PENDING' | 'PROCESSING' | 'COMPLETED' | 'FAILED'
export type SummaryStatus =
  | 'WAITING'
  | 'PENDING'
  | 'PROCESSING'
  | 'COMPLETED'
  | 'FAILED'
  | 'NOT_AVAILABLE'
export type SummaryType = 'AI' | 'META_DESCRIPTION' | 'EXCERPT' | 'NONE'
export type ReadStatus = 'ALL' | 'UNREAD' | 'READ'

/** 페이지 나눔 응답의 공통 필드(API.md 1.4). */
export interface Page<T> {
  items: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  hasNext: boolean
  hasPrevious: boolean
}

// ---- 인증 (API.md 3.1) ----

/** GET /api/auth/me, POST /api/auth/login, POST /api/auth/demo의 data. */
export interface CurrentUser {
  id: number
  username: string
  name: string
  role: Role
  dailySaveLimit: number | null
}

export interface LoginRequest {
  username: string
  password: string
}

export interface SignupRequest {
  name: string
  username: string
  password: string
}

export interface SignupResponse {
  username: string
  status: AccountStatus
}

// ---- 글 (API.md 3.2) ----

/** 목록 항목이며 POST /api/articles의 data도 같은 모양이다. */
export interface ArticleSummary {
  id: number
  title: string | null
  originalUrl: string
  source: string
  savedAt: string
  isRead: boolean
  extractStatus: ExtractStatus
  summaryStatus: SummaryStatus
  summaryType: SummaryType
  tags: string[]
}

/** GET /api/articles의 data. */
export interface ArticleListData extends Page<ArticleSummary> {
  unfilteredTotalElements: number
}

/** GET /api/articles/{articleId}의 data. contentHtml은 서버가 정제한 것만 온다(PRD 5.3). */
export interface ArticleDetail {
  id: number
  title: string | null
  originalUrl: string
  source: string
  author: string | null
  savedAt: string
  isRead: boolean
  extractStatus: ExtractStatus
  summaryStatus: SummaryStatus
  summaryType: SummaryType
  summaryPartial: boolean
  summaryLines: string[]
  fallbackSummary: string | null
  tags: string[]
  contentHtml: string | null
  contentTruncated: boolean
  contentSource: 'AUTO' | 'MANUAL' | null
}

/** PUT /api/articles/{articleId}/content 요청(API.md 22번). */
export interface ManualContentRequest {
  text: string
  html?: string
  title?: string
}

// ---- 회원 관리 (API.md 3.3) ----

export interface Member {
  id: number
  name: string
  username: string
  status: AccountStatus
  appliedAt: string
}

/** GET /api/admin/members의 data. */
export interface MemberListData {
  pendingMembers: Member[]
  members: Member[]
}
