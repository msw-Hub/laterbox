import { describe, expect, it } from 'vitest'
import type { ArticleDetail } from '../api/types'
import { buildSummaryView } from './readSummary'

const base: ArticleDetail = {
  id: 1, title: '제목', originalUrl: 'https://a.example.com/x', source: 'a.example.com', author: null,
  savedAt: '2026-12-12T10:00:00+09:00', isRead: false, extractStatus: 'COMPLETED', summaryStatus: 'COMPLETED',
  summaryType: 'AI', summaryPartial: false, summaryLines: ['하나', '둘', '셋'], fallbackSummary: null,
  tags: ['태그'], contentHtml: '<p>본문</p>', contentTruncated: false, contentSource: 'AUTO',
}

describe('buildSummaryView (SCREENS 6.2)', () => {
  // 막는 사고: 수집 전·실패 글에 빈 요약 상자가 함께 보임
  it('수집이 끝나지 않은 글은 요약 상자가 없다', () => {
    expect(buildSummaryView({ ...base, extractStatus: 'PROCESSING' })).toBeNull()
    expect(buildSummaryView({ ...base, extractStatus: 'FAILED' })).toBeNull()
  })

  it('AI 요약은 핵심 줄과 태그를 보이고, 앞부분 기반이면 배지와 안내가 붙는다', () => {
    const view = buildSummaryView({ ...base, summaryPartial: true })
    expect(view?.lines).toHaveLength(3)
    expect(view?.tags).toEqual(['태그'])
    expect(view?.badge?.label).toBe('앞부분 기반 요약')
  })

  // 막는 사고: AI 요약이 실패했는데 요약이 통째로 사라져 본문 발췌를 못 봄
  it('AI 요약 실패 글은 대체 요약을 유지하고 실패 배지를 보인다', () => {
    const view = buildSummaryView({
      ...base, summaryStatus: 'FAILED', summaryType: 'EXCERPT', summaryLines: [], tags: [], fallbackSummary: '발췌',
    })
    expect(view?.text).toBe('발췌')
    expect(view?.typeLabel).toBe('본문 발췌')
    expect(view?.badge).toEqual({ label: 'AI 요약 실패', tone: 'error' })
  })

  it('요약이 전혀 없으면 "요약 없음"과 안내 문구를 보인다', () => {
    const view = buildSummaryView({ ...base, summaryType: 'NONE', summaryStatus: 'NOT_AVAILABLE', summaryLines: [], tags: [] })
    expect(view?.typeLabel).toBe('요약 없음')
    expect(view?.text).toBe('표시할 요약이 없습니다.')
  })

  it('직접 넣은 본문의 AI 요약 대기는 발췌 안내를 보인다', () => {
    const view = buildSummaryView({
      ...base, contentSource: 'MANUAL', summaryStatus: 'PENDING', summaryType: 'EXCERPT', summaryLines: [], fallbackSummary: '발췌',
    })
    expect(view?.badge?.label).toBe('AI 요약 대기 중')
    expect(view?.note).toContain('직접 넣은 본문')
  })
})
