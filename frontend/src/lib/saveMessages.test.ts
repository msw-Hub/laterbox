import { describe, expect, it } from 'vitest'
import { ApiError } from '../api/client'
import { saveErrorView } from './saveMessages'

describe('saveErrorView', () => {
  // 막는 사고: 한도 숫자를 고정값으로 보여 줘 관리자(50)·회원(20) 설정과 달라짐
  it('하루 한도 초과는 서버가 준 숫자를 문구에 넣는다', () => {
    const view = saveErrorView(new ApiError(429, 'DAILY_SAVE_LIMIT_EXCEEDED', '한도', { dailyLimit: 20 }))
    expect(view.kind).toBe('limit')
    expect(view.title).toBe('오늘 저장할 수 있는 개수(20개)를 모두 사용했습니다.')
  })

  // 막는 사고: 잘못된 주소 사유를 구분해 내부 주소 정보를 짐작하게 함(SSRF 사유 비노출)
  it('형식 오류와 허용 불가 주소는 같은 문구를 쓴다', () => {
    const invalid = saveErrorView(new ApiError(400, 'INVALID_URL', 'x'))
    const validation = saveErrorView(new ApiError(400, 'VALIDATION_ERROR', 'x'))
    expect(invalid).toEqual(validation)
    expect(invalid.kind).toBe('invalid')
  })

  it('그 밖의 오류는 공통 문구를 쓴다', () => {
    expect(saveErrorView(new ApiError(403, 'DEMO_READ_ONLY', 'x')).kind).toBe('other')
  })
})
