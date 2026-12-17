import { ApiError } from '../api/client'
import { errorMessage } from './errorMessages'

/** 저장 창 오류 상자에 보여 줄 제목과 설명. SCREENS 5.3의 문구를 그대로 쓴다. */
export interface SaveErrorView {
  kind: 'invalid' | 'limit' | 'other'
  title: string
  detail?: string
}

export const BLANK_URL_VIEW: SaveErrorView = {
  kind: 'invalid',
  title: '웹 페이지 주소를 입력해 주세요.',
  detail: 'http 또는 https 주소만 저장할 수 있습니다.',
}

/** 저장 요청 오류(400·429·그 밖)를 저장 창 안내 문구로 바꾼다. 하루 한도는 서버가 준 숫자를 쓴다. */
export function saveErrorView(error: ApiError): SaveErrorView {
  if (error.errorCode === 'INVALID_URL' || error.errorCode === 'VALIDATION_ERROR') {
    return {
      kind: 'invalid',
      title: '올바르지 않거나 허용되지 않는 주소입니다.',
      detail: '외부에서 접근할 수 있는 http 또는 https(기본 포트) 주소만 저장할 수 있습니다.',
    }
  }
  if (error.errorCode === 'DAILY_SAVE_LIMIT_EXCEEDED') {
    return {
      kind: 'limit',
      title: error.dailyLimit === undefined
        ? '오늘 저장할 수 있는 개수를 모두 사용했습니다.'
        : `오늘 저장할 수 있는 개수(${error.dailyLimit}개)를 모두 사용했습니다.`,
      detail: '자정(한국 시간 기준)이 지나면 다시 저장할 수 있습니다.',
    }
  }
  return { kind: 'other', title: errorMessage(error) }
}
