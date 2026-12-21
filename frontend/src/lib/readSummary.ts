import type { ArticleDetail } from '../api/types'
import type { StatusTone } from './articleStatus'

// 읽기 화면 요약 상자의 표시 규칙(SCREENS 6.2, PRD FR-04·FR-05·FR-06). 화면은 이 결과를 그대로 그린다.
export interface SummaryView {
  typeLabel: string // 요약 종류(AI 요약, 메타 설명, 본문 발췌, 요약 없음)
  badge: { label: string; tone: StatusTone } | null // 보조 상태 배지. 색과 함께 항상 글자를 쓴다
  lines: string[] // AI 요약 핵심 줄(일반 텍스트)
  text: string | null // 대체 요약 또는 "표시할 요약이 없습니다."(일반 텍스트)
  tags: string[]
  note: string | null // 짧은 안내 문구
  tone: 'default' | 'muted' | 'warn' // 상자 바탕
}

const TYPE_LABEL = {
  AI: 'AI 요약',
  META_DESCRIPTION: '메타 설명',
  EXCERPT: '본문 발췌',
  NONE: '요약 없음',
} as const

/** 수집이 끝난 글의 요약 상자를 규칙대로 정한다. 수집 전·실패 글은 요약 상자 대신 안내 상자를 쓰므로 null이다. */
export function buildSummaryView(article: ArticleDetail): SummaryView | null {
  // 1. 수집이 끝나지 않았거나 실패한 글은 요약 상자를 숨긴다
  if (article.extractStatus !== 'COMPLETED') return null

  const { summaryStatus, summaryType, summaryPartial } = article
  const isAi = summaryType === 'AI' && article.summaryLines.length > 0
  const isManual = article.contentSource === 'MANUAL'

  // 2. 보조 배지와 안내 문구를 요약·수집 상태에서 고른다
  let badge: SummaryView['badge'] = null
  let note: string | null = null
  if (summaryStatus === 'FAILED') {
    badge = { label: 'AI 요약 실패', tone: 'error' }
    note = 'AI 요약에 실패해 본문 발췌를 유지하고 있습니다. 본문은 정상적으로 읽을 수 있습니다.'
  } else if (summaryStatus === 'PENDING') {
    badge = { label: 'AI 요약 대기 중', tone: 'warn' }
    note = isManual
      ? '직접 넣은 본문에서 앞부분을 발췌해 먼저 보여 줍니다.'
      : 'AI 요약이 완료되기 전까지 대체 요약을 먼저 보여 줍니다.'
  } else if (summaryStatus === 'PROCESSING') {
    badge = { label: 'AI 요약 중', tone: 'active' }
    note = 'AI 요약이 끝나면 이 자리에 핵심 요약이 표시됩니다.'
  } else if (isAi && summaryPartial) {
    badge = { label: '앞부분 기반 요약', tone: 'warn' }
    note = '본문이 길어 앞부분을 입력으로 만든 요약입니다.'
  }

  // 3. 요약 본문: AI 핵심 줄이 있으면 그것, 없으면 대체 요약, 둘 다 없으면 빈 안내
  const lines = isAi ? article.summaryLines : []
  const fallback = article.fallbackSummary?.trim()
  const text = isAi ? null : fallback || '표시할 요약이 없습니다.'
  const hasNoSummary = !isAi && !fallback

  return {
    typeLabel: hasNoSummary ? TYPE_LABEL.NONE : TYPE_LABEL[summaryType],
    badge,
    lines,
    text,
    tags: article.tags,
    note,
    tone: summaryStatus === 'FAILED' ? 'warn' : isAi ? 'default' : 'muted',
  }
}
