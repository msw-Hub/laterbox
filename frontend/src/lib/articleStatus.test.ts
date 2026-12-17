import { describe, expect, it } from 'vitest'
import { articleStatusLabels } from './articleStatus'

const labels = (extractStatus: Parameters<typeof articleStatusLabels>[0]['extractStatus'], summaryStatus: Parameters<typeof articleStatusLabels>[0]['summaryStatus'], summaryType: Parameters<typeof articleStatusLabels>[0]['summaryType']) =>
  articleStatusLabels({ extractStatus, summaryStatus, summaryType }).map((s) => s.label)

describe('articleStatusLabels (SCREENS 4.2)', () => {
  // 막는 사고: AI 요약까지 끝난 글에 "수집 완료·요약 완료·AI 요약"이 겹쳐 보여 목록이 복잡해짐
  it('AI 요약까지 끝난 글은 "AI 요약 완료" 하나로 줄인다', () => {
    expect(labels('COMPLETED', 'COMPLETED', 'AI')).toEqual(['AI 요약 완료'])
  })

  // 막는 사고: 수집 전·실패 글에 의미 없는 "요약 없음"이 붙음(FR-06)
  it('수집이 끝나지 않았거나 실패한 글은 요약 종류를 숨긴다', () => {
    expect(labels('PENDING', 'WAITING', 'NONE')).toEqual(['수집 대기', '요약 대기'])
    expect(labels('PROCESSING', 'WAITING', 'NONE')).toEqual(['본문 수집 중', '요약 대기'])
    expect(labels('FAILED', 'NOT_AVAILABLE', 'NONE')).toEqual(['수집 실패', '요약 불가'])
  })

  it('수집이 끝났으면 요약 상태와 요약 종류를 함께 보인다', () => {
    expect(labels('COMPLETED', 'PENDING', 'META_DESCRIPTION')).toEqual(['수집 완료', 'AI 요약 대기', '메타 설명'])
    expect(labels('COMPLETED', 'PROCESSING', 'EXCERPT')).toEqual(['수집 완료', 'AI 요약 중', '본문 발췌'])
    expect(labels('COMPLETED', 'FAILED', 'NONE')).toEqual(['수집 완료', 'AI 요약 실패', '요약 없음'])
  })

  // 막는 사고: 상태를 색으로만 구분함. 진행·대기·실패는 배지 톤을, 끝난 상태는 조용한 글자를 쓴다
  it('진행·대기·실패는 눈에 띄는 톤, 끝난 상태는 quiet이다', () => {
    const tones = articleStatusLabels({ extractStatus: 'COMPLETED', summaryStatus: 'FAILED', summaryType: 'NONE' }).map((s) => s.tone)
    expect(tones).toEqual(['quiet', 'error', 'quiet'])
  })
})
