import { ApiError } from '../api/client'

// errorCode(docs/API.md 6장)별 안내 문구. 화면에는 HTTP 상태 코드 숫자를 쓰지 않는다(SCREENS 1.3).
const MESSAGES: Record<string, string> = {
  VALIDATION_ERROR: '입력값이 올바르지 않습니다. 내용을 확인해 주세요.',
  INVALID_REQUEST: '요청을 처리할 수 없습니다. 페이지를 새로 고친 뒤 다시 시도해 주세요.',
  INVALID_URL: '저장할 수 없는 주소입니다. http 또는 https 주소를 확인해 주세요.',
  MEMBER_NOT_MANAGEABLE: '관리자와 데모 계정은 관리할 수 없습니다.',
  UNAUTHORIZED: '로그인이 필요합니다. 다시 로그인해 주세요.',
  INVALID_CREDENTIALS: '아이디 또는 비밀번호가 맞지 않습니다. 다시 확인해 주세요.',
  ACCOUNT_PENDING: '관리자 승인을 기다리는 계정입니다. 승인된 뒤 로그인할 수 있습니다.',
  ACCOUNT_SUSPENDED: '이용이 중지된 계정입니다. 관리자에게 문의해 주세요.',
  DEMO_READ_ONLY: '데모 계정은 읽기 전용이라 저장·읽음 변경·삭제를 할 수 없습니다.',
  ADMIN_REQUIRED: '회원 관리는 관리자만 이용할 수 있습니다.',
  CSRF_INVALID: '요청을 확인할 수 없습니다. 페이지를 새로 고친 뒤 다시 시도해 주세요.',
  NOT_FOUND: '요청한 내용을 찾을 수 없습니다.',
  ARTICLE_NOT_FOUND: '글을 찾을 수 없습니다. 이미 삭제되었을 수 있습니다.',
  MEMBER_NOT_FOUND: '회원을 찾을 수 없습니다. 목록을 새로 불러와 확인해 주세요.',
  USERNAME_ALREADY_EXISTS: '이미 사용 중인 아이디입니다. 다른 아이디를 입력해 주세요.',
  INVALID_MEMBER_STATUS: '현재 상태에서는 할 수 없는 작업입니다. 목록을 새로 불러와 확인해 주세요.',
  ARTICLE_CONTENT_LOCKED: '해당 글은 AI가 작업 중에 있어 수정이 불가능합니다.', // SCREENS 6.3. 수집 중 글에는 버튼을 두지 않는다
  LOGIN_RATE_LIMITED: '로그인 시도가 너무 많습니다. 잠시 후 다시 시도해 주세요.',
  SIGNUP_TEMPORARILY_UNAVAILABLE: '지금은 가입 신청이 많아 잠시 받지 않고 있습니다. 잠시 후 다시 시도해 주세요.',
  NETWORK_ERROR: '서버에 연결하지 못했습니다. 잠시 후 다시 시도해 주세요.',
  INTERNAL_SERVER_ERROR: '일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요.',
}

const FALLBACK_MESSAGE = '일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요.'

/** 오류를 화면에 보여 줄 한국어 안내 문구로 바꾼다. 알 수 없는 오류는 일반 문구를 쓴다. */
export function errorMessage(error: unknown): string {
  if (!(error instanceof ApiError)) return FALLBACK_MESSAGE
  // 하루 저장 한도는 서버 설정값이라 오류에 담긴 숫자를 그대로 쓴다(SCREENS 5.3 문구)
  if (error.errorCode === 'DAILY_SAVE_LIMIT_EXCEEDED') {
    const count = error.dailyLimit === undefined ? '' : `(${error.dailyLimit}개)`
    return `오늘 저장할 수 있는 개수${count}를 모두 사용했습니다. 자정(한국 시간 기준)이 지나면 다시 저장할 수 있습니다.`
  }
  return MESSAGES[error.errorCode] ?? FALLBACK_MESSAGE
}
