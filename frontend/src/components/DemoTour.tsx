import { useEffect, useLayoutEffect, useRef } from 'react'
import { createPortal } from 'react-dom'
import { neighborScene, TOUR_SCENES, TOUR_TOTAL_STEPS } from '../lib/demoTour'
import type { TourScene, TourSceneId, TourTarget } from '../lib/demoTour'

interface DemoTourProps {
  scene: TourScene
  onGo: (id: TourSceneId) => void // 이전·다음 장면으로. 다른 화면의 장면이면 부모가 화면을 옮긴다
  onSkip: () => void // 건너뛰기·Esc
  onFinish: () => void // 마지막 "시작하기"
}

const NARROW_WIDTH = 600 // 이 폭 이하에서는 카드를 화면 아래에 고정한다(style.css의 같은 기준)

/** 투어가 가리키는 화면 요소. 각 화면은 data-tour 속성으로 자리를 표시한다. */
function findTarget(target: TourTarget): HTMLElement | null {
  if (target === 'article-status') {
    // 상태 배지(진행·대기·실패)가 있는 첫 글의 상태 묶음
    const pill = document.querySelector<HTMLElement>('[data-tour="article-list"] .status-pill')
    return pill?.closest<HTMLElement>('.status-group') ?? null
  }
  return document.querySelector<HTMLElement>(`[data-tour="${target}"]`)
}

/** 누르기 유도 장면에서 사용자가 직접 누를 요소(키보드 Tab 순환에 넣는다). */
function findInteractive(target: TourTarget): HTMLElement | null {
  if (target === 'sample-article') return document.querySelector<HTMLElement>('[data-tour="sample-article"] .article-title a')
  return findTarget(target)
}

/** 데모 안내 투어(FR-16). 설명할 요소만 테두리로 남기고 나머지를 어둡게 하며, 단계 카드와 건너뛰기·이전·다음 버튼을 둔다. */
export function DemoTour({ scene, onGo, onSkip, onFinish }: DemoTourProps) {
  const highlightRef = useRef<HTMLDivElement>(null)
  const backdropRef = useRef<HTMLDivElement>(null)
  const cardRef = useRef<HTMLElement>(null)
  const skipRef = useRef<HTMLButtonElement>(null)
  const prevRef = useRef<HTMLButtonElement>(null)
  const nextRef = useRef<HTMLButtonElement>(null)
  const shownRef = useRef(false) // 강조 테두리가 이미 보이는지(처음 나타날 때는 이동 효과 없이 바로 놓는다)

  const prev = neighborScene(scene.id, -1)
  const isLast = scene.id === TOUR_SCENES[TOUR_SCENES.length - 1].id
  const centered = scene.target === null // 1·8단계는 가운데 카드. 가리킬 요소를 못 찾을 때도 place()가 가운데로 옮긴다

  // 강조 테두리와 카드 위치를 화면 요소에 맞춘다. 위치는 화면을 그린 뒤에야 알 수 있어 브라우저 기능으로 계산한다
  useLayoutEffect(() => {
    const highlight = highlightRef.current
    const card = cardRef.current
    if (!highlight || !card) return

    /** 1. 강조 테두리를 요소 둘레에 놓고 2. 넓은 화면이면 카드를 요소 옆에 둔다. */
    function place(animate: boolean) {
      if (!highlight || !card) return
      const narrow = window.innerWidth <= NARROW_WIDTH
      const target = scene.target ? findTarget(scene.target) : null
      // 가리킬 요소가 없으면(목록이 비었을 때 등) 전체를 어둡게 하고 카드를 가운데에 둔다
      if (backdropRef.current) backdropRef.current.hidden = Boolean(target)
      card.classList.toggle('tour-card--center', !target)
      if (!target) {
        highlight.hidden = true
        shownRef.current = false
        card.style.top = ''
        card.style.left = ''
        return
      }

      // 1. 여백을 두고 화면 안으로 자른 사각형. 좁은 화면은 아래 카드에 가리지 않는 곳까지만
      const rect = target.getBoundingClientRect()
      const pad = 6
      const maxBottom = narrow ? Math.max(80, window.innerHeight - card.offsetHeight - 24) : window.innerHeight - 8
      const top = Math.max(8, rect.top - pad)
      const left = Math.max(8, rect.left - pad)
      const right = Math.min(window.innerWidth - 8, rect.right + pad)
      const bottom = Math.min(maxBottom, rect.bottom + pad)
      const instant = !shownRef.current || !animate
      highlight.classList.toggle('tour-highlight--instant', instant)
      highlight.hidden = false
      highlight.style.top = `${top}px`
      highlight.style.left = `${left}px`
      highlight.style.width = `${Math.max(24, right - left)}px`
      highlight.style.height = `${Math.max(24, bottom - top)}px`
      if (instant) {
        void highlight.offsetWidth // 바로 놓은 위치를 먼저 반영해야 다음 이동부터 효과가 걸린다
        highlight.classList.remove('tour-highlight--instant')
      }
      shownRef.current = true

      if (narrow) {
        card.style.top = ''
        card.style.left = ''
        return
      }

      // 2. 오른쪽 → 왼쪽 → 아래 → 위 순서로 자리가 되는 곳에 두고, 화면 밖으로 나가지 않게 한다
      const anchorEl = scene.anchor ? findTarget(scene.anchor)?.closest<HTMLElement>('dialog') ?? target : target
      const anchor = anchorEl.getBoundingClientRect()
      const cardW = card.offsetWidth
      const cardH = card.offsetHeight
      const gap = 16
      const margin = 16
      const vw = window.innerWidth
      const vh = window.innerHeight
      let cardLeft: number
      let cardTop: number
      if (vw - (anchor.right + gap) >= cardW + margin) {
        cardLeft = anchor.right + gap
        cardTop = rect.top
      } else if (anchor.left - gap >= cardW + margin) {
        cardLeft = anchor.left - gap - cardW
        cardTop = rect.top
      } else if (vh - (bottom + gap) >= cardH + margin) {
        cardLeft = left
        cardTop = bottom + gap
      } else if (top - gap >= cardH + margin) {
        cardLeft = left
        cardTop = top - gap - cardH
      } else {
        cardLeft = vw - cardW - margin
        cardTop = vh - cardH - margin
      }
      card.style.left = `${Math.round(Math.max(margin, Math.min(cardLeft, vw - cardW - margin)))}px`
      card.style.top = `${Math.round(Math.max(margin, Math.min(cardTop, vh - cardH - margin)))}px`
    }

    // 3. 저장 창 미리보기처럼 같은 때 열리는 요소가 자리를 잡은 뒤(다음 그리기)에 계산한다. 그동안 카드는 감춰 둔다
    card.style.visibility = 'hidden'
    let frame = 0
    let tries = 0
    const start = () => {
      // 같은 때 여는 저장 창은 열리기 전까지 크기가 0이다. 자리가 잡힐 때까지 몇 번 더 기다린다(못 잡으면 가운데 카드로)
      const pending = scene.target ? findTarget(scene.target) : null
      if (pending && pending.getClientRects().length === 0 && tries < 20) {
        tries += 1
        frame = window.requestAnimationFrame(start)
        return
      }
      // 4. 가리킬 요소가 화면 밖이거나 아래 카드에 가리면 보이는 곳으로 스크롤한다
      const target = scene.target ? findTarget(scene.target) : null
      if (target && !target.closest('dialog')) {
        const rect = target.getBoundingClientRect()
        const visibleBottom = window.innerWidth <= NARROW_WIDTH ? window.innerHeight * 0.5 : window.innerHeight
        if (rect.top < 0 || rect.top > visibleBottom - 80) window.scrollBy(0, rect.top - 80)
      }
      place(true)

      // 5. 카드가 새로 나타나는 효과를 다시 걸고 포커스를 카드로 옮긴다
      card.style.visibility = ''
      card.classList.remove('tour-card--entering')
      void card.offsetWidth // 같은 클래스를 다시 붙여도 효과가 처음부터 돌게 한다
      card.classList.add('tour-card--entering')
      card.focus({ preventScroll: true })
    }
    frame = window.requestAnimationFrame(start)

    const replace = () => place(false)
    window.addEventListener('resize', replace)
    window.addEventListener('scroll', replace, true)
    return () => {
      window.cancelAnimationFrame(frame)
      window.removeEventListener('resize', replace)
      window.removeEventListener('scroll', replace, true)
    }
  }, [scene])

  // Esc는 건너뛰기, Tab은 누를 요소와 카드 버튼 안에서만 돈다(대화상자 밖으로 포커스가 새지 않게)
  useEffect(() => {
    function handleKey(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        event.preventDefault()
        onSkip()
        return
      }
      if (event.key !== 'Tab') return
      const items: HTMLElement[] = []
      const interactive = scene.interactive && scene.target ? findInteractive(scene.target) : null
      if (interactive) items.push(interactive)
      for (const ref of [skipRef, prevRef, nextRef]) {
        if (ref.current) items.push(ref.current)
      }
      event.preventDefault()
      const current = items.indexOf(document.activeElement as HTMLElement)
      let nextIndex: number
      if (event.shiftKey) nextIndex = current <= 0 ? items.length - 1 : current - 1
      else nextIndex = current === -1 ? 0 : (current + 1) % items.length
      items[nextIndex].focus()
    }
    document.addEventListener('keydown', handleKey)
    return () => document.removeEventListener('keydown', handleKey)
  }, [scene, onSkip])

  function goNext() {
    const next = neighborScene(scene.id, 1)
    if (next) onGo(next.id)
    else onFinish()
  }

  // 화면의 다른 요소가 만드는 쌓임 순서에 묻히지 않도록 body 바로 아래에 그린다
  return createPortal(
    <>
      <div className="tour-blocker" />
      <div ref={backdropRef} className="tour-backdrop" hidden={!centered} />
      <div
        ref={highlightRef}
        className={scene.interactive && !scene.pulseInside ? 'tour-highlight tour-highlight--pulse' : 'tour-highlight'}
        hidden
      />
      <section
        ref={cardRef}
        className={centered ? 'tour-card tour-card--center' : 'tour-card'}
        role="dialog"
        aria-modal="true"
        aria-labelledby="tour-title"
        aria-describedby="tour-desc"
        tabIndex={-1}
      >
        <div className="tour-card-top">
          <span className="tour-step-badge">{scene.step} / {TOUR_TOTAL_STEPS}</span>
        </div>
        <h2 id="tour-title" className="tour-title">{scene.title}</h2>
        <p id="tour-desc" className="tour-desc">{scene.desc}</p>
        {scene.showFlow && (
          <ol className="tour-flow" aria-label="처리 흐름">
            <li className="tour-flow-step">주소 저장</li>
            <li className="tour-flow-arrow" aria-hidden="true">→</li>
            <li className="tour-flow-step">본문 수집</li>
            <li className="tour-flow-arrow" aria-hidden="true">→</li>
            <li className="tour-flow-step">AI 요약</li>
            <li className="tour-flow-arrow" aria-hidden="true">→</li>
            <li className="tour-flow-step">읽기</li>
          </ol>
        )}
        <div className="tour-actions">
          <button ref={skipRef} type="button" className="btn btn-link" onClick={onSkip}>건너뛰기</button>
          <div className="tour-nav-actions">
            {prev && <button ref={prevRef} type="button" className="btn" onClick={() => onGo(prev.id)}>이전</button>}
            <button ref={nextRef} type="button" className="btn btn-primary" onClick={goNext}>
              {isLast ? '시작하기' : '다음'}
            </button>
          </div>
        </div>
      </section>
    </>,
    document.body,
  )
}
