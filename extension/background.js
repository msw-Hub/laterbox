// 툴바 버튼을 누르면 지금 탭 주소로 laterbox 저장 주소(/save?url=…)를 바로 옆 새 탭에 연다(PRD FR-17, Task 108).
// 확장은 API를 부르지 않고 화면만 연다. 로그인 확인·저장·CSRF는 우리 화면이 그대로 맡는다(SEC-04 그대로).

const DEFAULT_ORIGIN = 'http://localhost:8080' // config.js가 없을 때 쓰는 개발 PC 주소

// 사이트 주소는 git에서 뺀 config.js에서 읽는다. 서버의 .env처럼 PC마다 다른 값이라 코드에 적지 않는다
try {
  importScripts('config.js')
} catch (error) {
  console.warn('config.js가 없어 기본 주소를 씁니다. config.example.js를 config.js로 복사해 주소를 적어 주세요.', error)
}

/** 설정한 사이트 주소를 끝 슬래시 없이 돌려준다. */
function laterboxOrigin() {
  const origin = typeof self.LATERBOX_ORIGIN === 'string' && self.LATERBOX_ORIGIN ? self.LATERBOX_ORIGIN : DEFAULT_ORIGIN
  return origin.replace(/\/+$/, '')
}

/** 지금 탭 주소로 저장 창 주소를 만든다. http·https가 아닌 페이지(크롬 설정 화면 등)는 빈 저장 창을 연다. */
function saveUrl(tabUrl) {
  // 1. 저장할 수 있는 주소인지 본다. 서버도 http·https만 받는다
  const params = new URLSearchParams()
  if (typeof tabUrl === 'string' && /^https?:\/\//i.test(tabUrl)) params.set('url', tabUrl)

  // 2. 주소가 있으면 빠른 저장 주소로, 없으면 목록의 저장 창으로
  const query = params.toString()
  return query ? `${laterboxOrigin()}/save?${query}` : `${laterboxOrigin()}/?save=1`
}

// 누른 순간 activeTab 권한으로 그 탭의 주소를 읽을 수 있다(다른 탭·다른 때는 읽지 않는다)
chrome.action.onClicked.addListener((tab) => {
  chrome.tabs.create({ url: saveUrl(tab.url), index: tab.index + 1, openerTabId: tab.id })
})
