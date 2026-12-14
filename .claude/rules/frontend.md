---
paths:
  - "frontend/**"
---

# 프론트엔드 규칙 (React · TypeScript · Vite)

구현은 Claude(`frontend-dev`)에게 모두 맡긴다(2026-12-15 사용자 결정). 사용자는 화면과 동작을 보고 확인하므로, 코드는 **적은 파일, 적은 의존성, 한 가지 방식**으로 쓴다.

기준 문서: 동작은 `docs/PRD.md`, 화면 값과 상태는 `docs/SCREENS.md`, 모양은 `docs/mockups/`, API는 `docs/API.md`. 어긋나면 PRD를 따르고 보고한다. 테스트는 `testing.md` 6절을 따른다.

## 1. 맡은 범위

- 컴포넌트를 나누는 방법, 파일 이름, 내부 상태처럼 **화면에 드러나지 않는 선택은 묻지 않고 정한다.**
- 묻거나 보고할 것: 시안이나 필드표와 달라지는 화면, API 계약 변경, 새 라이브러리.

## 2. 쓰는 것과 쓰지 않는 것

| 필요한 일 | 쓰는 것 | 넣지 않는 것 |
|---|---|---|
| 화면 이동, 조회, 변경 | React Router의 데이터 방식(`createBrowserRouter`, `loader`, `action`, `useFetcher`) | TanStack Query, Zustand, Redux |
| HTTP | `fetch`를 감싼 `src/api/client.ts` | axios |
| 폼 | 기본 `<form>`과 `FormData` | React Hook Form, Zod |
| 스타일 | 시안의 `style.css` | Tailwind, UI 라이브러리, CSS-in-JS |

React Router는 `action`이 끝나면 화면 데이터를 다시 불러오고, 화면을 옮기면 이전 요청을 취소한다(context7 `/remix-run/react-router`). 다시 조회하는 코드나 오래된 응답을 막는 코드를 직접 만들 필요가 줄어 라이브러리를 더하지 않는다. 정확한 사용법은 Task 076에서 설치한 버전의 문서로 확인한다.

## 3. 폴더

```
src/
├── main.tsx
├── router.tsx        # 주소, loader·action 연결, 로그인·관리자 확인
├── api/
│   ├── client.ts     # fetch 공통부: CommonResponse 해석, 오류, CSRF
│   ├── types.ts      # docs/API.md의 요청·응답 타입
│   └── auth.ts, articles.ts, members.ts
├── pages/            # login, signup, list, read, admin
│   └── list/         # ListPage.tsx와 이 화면에서만 쓰는 컴포넌트, loader·action
├── components/       # 두 화면 이상에서 쓰는 것만
├── lib/              # 날짜 표시, 오류 문구, 상태 문구
└── styles/           # 시안의 style.css
```

- 한 화면에서만 쓰는 것은 그 화면 폴더에 둔다. **두 번째로 쓸 때** `components/`로 올린다.
- 화면 폴더끼리 서로 import하지 않는다.
- 한 번만 쓰는 짧은 JSX는 컴포넌트로 빼지 않는다. 파일이 250줄쯤 되면 나눌 곳을 찾는다.

## 4. 상태를 두는 곳

| 값 | 위치 |
|---|---|
| 서버 데이터 | `loader` 결과. `useState`에 복사하지 않는다 |
| 검색어, 태그, 읽음 필터, 페이지 | URL 쿼리. 새로고침과 뒤로 가기에도 유지된다 |
| 로그인한 사용자 | 최상위 `loader`의 `/api/auth/me` 결과 |
| 창 열림, 입력 중인 값 | 그 컴포넌트의 `useState` |

- 계산해서 얻을 수 있는 값은 상태로 두지 않는다.
- `useEffect`는 브라우저 기능(포커스, 이벤트 구독)에만 쓴다. 데이터 조회에는 쓰지 않는다.
- `useMemo`와 `useCallback`은 실제로 느린 것을 확인한 뒤에만 쓴다.

## 5. API

- 모든 요청은 `api/client.ts`를 거친다. 컴포넌트에서 `fetch`를 직접 부르지 않는다. 주소는 상대 경로 `/api`만 쓴다.
- 공통부가 맡는 일
  1. 성공이면 `data`를 돌려준다. 글 저장(`202` 새 글, `200` 이미 저장한 글)처럼 상태 코드로 동작이 갈리는 요청은 `status`도 함께 돌려준다. 실패면 `status`, `errorCode`, `fieldErrors`와 계약의 추가 필드(`dailyLimit` 등)를 담은 오류를 던진다.
  2. 모든 요청은 `credentials: "same-origin"`으로 보낸다. 앱을 처음 열 때(로그인·회원가입 화면 포함) `GET /api/auth/csrf`로 토큰을 받고, 변경 요청에는 `XSRF-TOKEN` 쿠키 값을 `X-XSRF-TOKEN` 헤더로 보낸다. 로그인·데모 로그인·로그아웃 뒤에는 토큰을 다시 받는다(`docs/API.md` 1.5절, 2장).
  3. 보호된 화면과 요청에서 `401 UNAUTHORIZED`면 로그인 화면으로 보낸다(`docs/SCREENS.md` 1.3절). 로그인·회원가입 화면에서 로그인 여부를 확인한 `/api/auth/me`가 401이면 옮기지 않고 그 화면을 그대로 보여 준다.
  4. `loader`의 `request.signal`을 넘겨 취소가 되게 한다.
- 타입은 `api/types.ts` 한 곳에 `docs/API.md`의 이름 그대로 쓴다. 필드를 추측하지 않고 변환 계층을 두지 않는다.
- 안내 문구는 `lib/errorMessages.ts`에서 `errorCode`로 고르고, 한도 숫자는 오류에 담긴 `dailyLimit`을 쓴다. 상태 코드 숫자를 화면에 쓰지 않는다.
- 가짜 API(MSW)는 개발할 때 아직 없는 API에만 쓴다. 필요한 API가 다 있으면 설치하지 않는다.

## 6. 화면과 코드

- 시안의 HTML 구조와 클래스 이름을 그대로 옮긴다. 색과 간격은 `style.css`의 변수만 쓴다.
- 데이터를 보여 주는 화면에는 로딩, 오류, 빈 상태를 함께 만든다. 처리 중에는 버튼을 막아 두 번 보내지 않게 한다.
- 요약과 사용자 입력은 글자로만 보여 준다. `dangerouslySetInnerHTML`은 서버가 정제한 글 본문 한 곳에만 쓴다(PRD 5.3).
- 비밀번호와 세션을 브라우저 저장소나 콘솔에 남기지 않는다. 비밀 값을 `VITE_` 변수에 넣지 않는다.
- 역할에 따라 버튼을 숨기는 것은 편의다. 차단은 서버가 한다.
- 버튼은 `<button>`, 이동은 `<Link>`, 입력칸에는 `<label>`을 쓴다. 창을 닫으면 원래 자리로 포커스를 돌린다. `alert`와 `confirm`은 쓰지 않는다.
- TypeScript는 `strict`로 쓰고 `any`를 쓰지 않는다. enum 대신 문자열 유니온을 쓴다.
- 컴포넌트는 함수형, 이름 있는 export로 쓴다. 목록의 `key`에는 ID를 쓴다.
- 주석은 컴포넌트와 훅 위 한 줄, 그리고 이유가 바로 보이지 않는 곳에만 단다. 인증과 CSRF 코드에는 보안상 이유를 적는다.

## 7. 확인

1. 타입 검사와 빌드를 각각 실행해 종료 코드를 확인한다.
2. 브라우저에서 바뀐 화면을 1440px과 390px로 열고, 바뀐 동작을 직접 해 본다. 콘솔 오류가 0건이어야 한다.
3. 역할에 따라 달라지는 화면이면 관리자, 회원, 데모로 본다.
4. 스크린샷은 최종 확인 때 화면마다 한 장만 찍는다.

패키지 관리는 npm으로 하고 `package-lock.json`을 커밋한다. 버전은 `docs/TECH.md` 4절에 적고 고정한다.
