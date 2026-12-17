import type { ArticleSummary, ExtractStatus, SummaryStatus, SummaryType } from '../api/types'

// 목록 항목의 수집·요약 상태 표시 규칙(SCREENS 4.2, PRD 4.2·FR-06).
// 끝난 상태는 조용한 글자(quiet), 진행·대기·실패만 눈에 띄는 배지로 보인다. 색만으로 구분하지 않고 항상 글자를 함께 쓴다.
export type StatusTone = 'quiet' | 'active' | 'warn' | 'error'

export interface StatusLabel {
  label: string
  tone: StatusTone
}

const EXTRACT: Record<ExtractStatus, StatusLabel> = {
  PENDING: { label: '수집 대기', tone: 'active' },
  PROCESSING: { label: '본문 수집 중', tone: 'active' },
  COMPLETED: { label: '수집 완료', tone: 'quiet' },
  FAILED: { label: '수집 실패', tone: 'error' },
}

const SUMMARY: Record<SummaryStatus, StatusLabel> = {
  WAITING: { label: '요약 대기', tone: 'quiet' },
  PENDING: { label: 'AI 요약 대기', tone: 'warn' },
  PROCESSING: { label: 'AI 요약 중', tone: 'active' },
  COMPLETED: { label: '요약 완료', tone: 'quiet' },
  FAILED: { label: 'AI 요약 실패', tone: 'error' },
  NOT_AVAILABLE: { label: '요약 불가', tone: 'quiet' },
}

const SUMMARY_TYPE: Record<SummaryType, string> = {
  AI: 'AI 요약',
  META_DESCRIPTION: '메타 설명',
  EXCERPT: '본문 발췌',
  NONE: '요약 없음',
}

/** 목록 항목 2행에 보일 상태 글자들을 규칙대로 고른다. */
export function articleStatusLabels(
  article: Pick<ArticleSummary, 'extractStatus' | 'summaryStatus' | 'summaryType'>,
): StatusLabel[] {
  const { extractStatus, summaryStatus, summaryType } = article

  // 1. AI 요약까지 끝난 글은 추출 상태·요약 상태·요약 종류를 "AI 요약 완료" 하나로 줄인다
  if (extractStatus === 'COMPLETED' && summaryStatus === 'COMPLETED' && summaryType === 'AI') {
    return [{ label: 'AI 요약 완료', tone: 'quiet' }]
  }

  // 2. 그 밖에는 수집 상태와 요약 상태를 보인다
  const labels = [EXTRACT[extractStatus], SUMMARY[summaryStatus]]

  // 3. 요약 종류는 본문 수집이 끝난 글에만 보인다(수집 전·실패 글은 항상 NONE이라 의미가 없다, FR-06)
  if (extractStatus === 'COMPLETED') {
    labels.push({ label: SUMMARY_TYPE[summaryType], tone: 'quiet' })
  }
  return labels
}
