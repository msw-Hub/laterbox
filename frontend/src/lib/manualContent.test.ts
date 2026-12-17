import { describe, expect, it } from 'vitest'
import { buildManualRequest, decidePastedHtml, validateManualText } from './manualContent'

describe('decidePastedHtml', () => {
  const html = '<p>본문</p>'

  // 막는 사고: 이어 붙인 글에 앞서 보관한 서식을 씌워 고친 내용이 무시됨
  it('빈 칸이나 전체 선택일 때만 서식을 보관한다', () => {
    expect(decidePastedHtml({ value: '', selectionStart: 0, selectionEnd: 0, html })).toBe(html)
    expect(decidePastedHtml({ value: 'abc', selectionStart: 0, selectionEnd: 3, html })).toBe(html)
    expect(decidePastedHtml({ value: 'abc', selectionStart: 3, selectionEnd: 3, html })).toBeNull()
  })

  // 막는 사고: 빈 HTML(iPhone Safari)이나 상한 초과 HTML을 보내 서버 400
  it('HTML이 비었거나 1,000,000자를 넘으면 보관하지 않는다', () => {
    expect(decidePastedHtml({ value: '', selectionStart: 0, selectionEnd: 0, html: '  ' })).toBeNull()
    expect(decidePastedHtml({ value: '', selectionStart: 0, selectionEnd: 0, html: 'a'.repeat(1_000_001) })).toBeNull()
  })
})

describe('validateManualText', () => {
  it('공백뿐이거나 1,000,000자를 넘으면 문구를 돌려주고 경계는 통과한다', () => {
    expect(validateManualText('  \n')).toBe('본문을 입력해 주세요.')
    expect(validateManualText('a'.repeat(1_000_001))).toContain('1,000,000자')
    expect(validateManualText('a'.repeat(1_000_000))).toBeNull()
  })
})

describe('buildManualRequest', () => {
  it('서식과 제목은 있을 때만 요청에 넣는다', () => {
    expect(buildManualRequest('본문', null, ' ')).toEqual({ text: '본문' })
    expect(buildManualRequest('본문', '<p>본문</p>', ' 새 제목 ')).toEqual({ text: '본문', html: '<p>본문</p>', title: '새 제목' })
  })
})
