import { describe, expect, it } from 'vitest'
import { ApiError } from '../api/client'
import { errorMessage } from './errorMessages'
import { formatDate } from './format'

describe('errorMessage', () => {
  // 막는 사고: 한도 숫자를 화면에 하드코딩해 설정값과 어긋남
  it('하루 저장 한도 초과는 오류에 담긴 한도 숫자를 쓴다', () => {
    const error = new ApiError(429, 'DAILY_SAVE_LIMIT_EXCEEDED', '', { dailyLimit: 20 })
    expect(errorMessage(error)).toBe('오늘 저장할 수 있는 개수(20개)를 모두 사용했습니다. 자정(한국 시간 기준)이 지나면 다시 저장할 수 있습니다.')
  })

  // 막는 사고: 서버 detail이나 상태 코드 숫자가 화면에 그대로 나감
  it('errorCode로 한국어 문구를 고르고 상태 코드 숫자를 쓰지 않는다', () => {
    const error = new ApiError(403, 'DEMO_READ_ONLY', 'server detail')
    const message = errorMessage(error)
    expect(message).toContain('읽기 전용')
    expect(message).not.toMatch(/\d{3}/)
  })

  it('모르는 errorCode나 ApiError가 아닌 오류는 일반 문구를 쓴다', () => {
    expect(errorMessage(new ApiError(500, 'SOMETHING_NEW', ''))).toContain('일시적인 오류')
    expect(errorMessage(new Error('x'))).toContain('일시적인 오류')
  })
})

describe('formatDate', () => {
  // 막는 사고: 시간대 변환으로 저장일이 하루 어긋남(서버가 +09:00으로 내려 줌, API.md 1.4)
  it('ISO 시각에서 날짜 부분만 자른다', () => {
    expect(formatDate('2026-12-12T00:30:00+09:00')).toBe('2026-12-12')
  })
})
