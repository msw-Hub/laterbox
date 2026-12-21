// 데모 안내 투어(FR-16, Task 109)의 장면 정의와 "이미 봤음" 기록. 화면 부품(DemoTour)과 목록·읽기 화면이 함께 쓴다.

export type TourSceneId =
  | '1'
  | '2-btn'
  | '2-modal'
  | '3'
  | '4'
  | '5'
  | '6'
  | '7-click'
  | '7-summary'
  | '8'

export type TourTarget =
  | 'save-btn' // 머리글 + 글 저장(데모에게는 이 장면에서만 보인다)
  | 'save-url' // 저장 창 미리보기의 주소 입력칸
  | 'bookmarklet' // 저장 창의 빠른 저장 버튼 설치
  | 'article-list' // 글 목록
  | 'article-status' // 상태 배지가 있는 첫 글의 상태 묶음
  | 'list-controls' // 검색칸과 읽음 필터
  | 'sample-article' // 요약이 끝난 예시 글
  | 'summary-box' // 읽기 화면의 요약 상자

export interface TourScene {
  id: TourSceneId
  step: number // 카드에 보이는 단계 번호. 누르기 유도 장면은 같은 번호 안에 묶는다
  page: 'list' | 'read'
  target: TourTarget | null // 없으면 가운데 카드
  anchor?: TourTarget // 말풍선을 놓을 기준(저장 창 미리보기에서는 창 바깥)
  interactive?: boolean // 강조한 곳을 직접 눌러야 넘어가는 장면(카드의 다음 버튼도 같은 일을 한다)
  pulseInside?: boolean // 테두리 대신 글 상자 안 제목을 깜박인다(바깥이 어두워 테두리 효과가 보이지 않는다)
  showFlow?: boolean // 서비스 흐름 그림(주소 저장 → 본문 수집 → AI 요약 → 읽기)
  title: string
  desc: string
}

export const TOUR_TOTAL_STEPS = 8

export const TOUR_SCENES: TourScene[] = [
  {
    id: '1', step: 1, page: 'list', target: null, showFlow: true,
    title: 'laterbox는 나중에 읽을 기술 글을 모아 두는 곳입니다',
    desc: '글 주소를 저장해 두면 서버가 본문을 모으고, 집 노트북의 AI가 요약을 붙여 줍니다. 데모 화면을 따라 핵심 기능을 가볍게 둘러보세요.',
  },
  {
    id: '2-btn', step: 2, page: 'list', target: 'save-btn', interactive: true,
    title: '글을 저장할 때는 이 버튼을 누릅니다',
    desc: '위쪽의 "+ 글 저장" 버튼을 눌러 보세요. 저장 창이 어떻게 생겼는지 미리 볼 수 있습니다.',
  },
  {
    id: '2-modal', step: 2, page: 'list', target: 'save-url', anchor: 'bookmarklet',
    title: '여기에 글 주소를 넣고 저장합니다',
    desc: '예시처럼 웹 페이지 주소를 입력하면 수집이 시작됩니다. 데모에서는 저장되지 않으며, 회원은 하루에 정해진 개수까지 저장할 수 있습니다.',
  },
  {
    id: '3', step: 3, page: 'list', target: 'bookmarklet', anchor: 'bookmarklet',
    title: '읽던 페이지에서 바로 저장할 수도 있습니다',
    desc: '아래 버튼을 즐겨찾기 막대에 끌어다 두면, 읽던 글에서 한 번 눌러 주소가 채워진 저장 창을 열 수 있습니다. 크롬 확장(개발자 모드)으로도 같은 일을 합니다.',
  },
  {
    id: '4', step: 4, page: 'list', target: 'article-list',
    title: '저장한 글이 여기에 차곡차곡 쌓입니다',
    desc: '제목과 출처, 저장일은 물론 AI가 붙여 준 태그까지 한눈에 볼 수 있습니다.',
  },
  {
    id: '5', step: 5, page: 'list', target: 'article-status',
    title: '처리 과정이 글마다 상태로 보입니다',
    desc: '수집 대기 → 요약 대기 → AI 요약 완료 순서로 바뀝니다. 중간에 실패하면 어떤 이유인지 함께 알려 줍니다.',
  },
  {
    id: '6', step: 6, page: 'list', target: 'list-controls',
    title: '검색과 필터로 원하는 글만 골라 봅니다',
    desc: '검색칸에서 제목·출처로 찾고 읽음 상태로 걸러 볼 수 있습니다. 글의 태그를 누르면 그 태그로 거릅니다.',
  },
  {
    id: '7-click', step: 7, page: 'list', target: 'sample-article', interactive: true, pulseInside: true,
    title: '예시 글을 눌러 읽기 화면을 열어 보세요',
    desc: 'AI 요약이 끝난 글입니다. 이 글을 누르면 요약과 본문이 어떻게 보이는지 확인할 수 있습니다.',
  },
  {
    id: '7-summary', step: 7, page: 'read', target: 'summary-box',
    title: '요약을 먼저 훑어보고 본문으로 내려갑니다',
    desc: 'AI가 정리한 3~5문장 요약과 태그가 맨 위에 보입니다. 아래에는 광고와 메뉴를 걷어낸 본문이 이어집니다.',
  },
  {
    id: '8', step: 8, page: 'read', target: null,
    title: '둘러보기를 마쳤습니다',
    desc: '데모는 읽기 전용이며, 회원가입 후 관리자 승인을 받으면 직접 글을 저장할 수 있습니다. 이 안내는 위쪽 띠의 "안내 다시 보기"에서 언제든 다시 열 수 있습니다.',
  },
]

/** 주소의 tour 값을 장면으로 바꾼다. 모르는 값이면 null(투어를 띄우지 않는다). */
export function findTourScene(raw: string | null): TourScene | null {
  if (raw === null) return null
  return TOUR_SCENES.find((scene) => scene.id === raw) ?? null
}

/** 앞뒤 장면. 처음과 끝에서는 null. */
export function neighborScene(id: TourSceneId, offset: -1 | 1): TourScene | null {
  const index = TOUR_SCENES.findIndex((scene) => scene.id === id)
  return TOUR_SCENES[index + offset] ?? null
}

const SEEN_KEY = 'laterbox.demoTourSeen' // 투어를 끝냈거나 건너뛴 브라우저. 계정 정보가 아니라 안내를 다시 띄우지 않기 위한 표시만 남긴다

/** 이 브라우저에서 투어를 이미 봤는지. 저장소를 쓸 수 없으면(사생활 보호 모드 등) 본 것으로 보고 자동으로 띄우지 않는다. */
export function hasSeenTour(): boolean {
  try {
    return window.localStorage.getItem(SEEN_KEY) === '1'
  } catch {
    return true
  }
}

/** 투어를 끝냈거나 건너뛰었다고 남긴다. 실패해도 화면 동작에는 영향이 없으므로 무시한다. */
export function markTourSeen(): void {
  try {
    window.localStorage.setItem(SEEN_KEY, '1')
  } catch {
    // 저장소를 쓸 수 없으면 다음에 다시 뜰 뿐이다
  }
}
