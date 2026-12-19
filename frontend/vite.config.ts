import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      // 개발 중에는 /api 요청을 개발 PC Docker의 api 컨테이너(8080)로 넘긴다.
      // 브라우저가 붙인 Origin(http://localhost:5173)은 프록시가 바꾸지 않고 그대로 전달하므로,
      // 서버의 Origin 검사(SEC-04)는 허용 출처에 5173이 든 개발 설정(ALLOWED_ORIGINS)으로 통과한다.
      // changeOrigin은 Host 헤더만 대상 주소로 바꾸며 Origin과 무관하다. 쓰지 않는다.
      '/api': {
        target: 'http://localhost:8080',
      },
    },
  },
  // 빌드본 확인(vite preview)에는 백엔드와 같은 CSP를 붙여 배포와 같은 규칙으로 화면을 본다(PRD SEC-11, Task 112).
  // 기준 값은 backend SecurityConfig.CONTENT_SECURITY_POLICY다. 바꾸면 함께 바꾼다.
  // Task 105에서 백엔드가 화면을 함께 제공하면 그 응답에 CSP가 붙으므로 이 설정은 지워도 된다.
  // 개발 서버(server)에는 넣지 않는다. React 새로고침(HMR)이 인라인 스크립트를 써서 script-src 'self'에 막히기 때문이다.
  // 개발 서버는 배포에 쓰이지 않으므로, CSP 위반은 이 빌드본 확인에서 잡는다.
  preview: {
    // 개발 서버와 같은 5173을 쓴다. 서버의 Origin 검사(SEC-04)가 개발 설정에서 8080과 5173만 허용하고 preview 기본 포트 4173은 허용하지 않으므로
    // 서버 설정을 바꾸지 않고 로그인·저장까지 확인할 수 있다. 개발 서버와 동시에 띄우지 않는다
    port: 5173,
    strictPort: true,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
      },
    },
    headers: {
      'Content-Security-Policy':
        "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self'; connect-src 'self'; " +
        "object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'",
    },
  },
  test: {
    // API 공통부와 순수 함수만 시험하므로 브라우저 환경(jsdom)은 쓰지 않는다
    environment: 'node',
    include: ['src/**/*.test.ts'],
  },
})
