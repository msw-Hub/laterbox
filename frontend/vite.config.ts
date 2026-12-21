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
  // 빌드본 확인(vite preview). CSP(PRD SEC-11)는 여기 두지 않는다. 배포에서는 백엔드가 화면을 함께 주며 그 응답에
  // CSP가 붙으므로(Task 105), CSP까지 확인하려면 api 이미지를 빌드해 8080으로 연다.
  // 개발 서버(server)에도 넣지 않는다. React 새로고침(HMR)이 인라인 스크립트를 써서 script-src 'self'에 막히기 때문이다.
  // // Task 112에서 두었던 preview CSP(배포 전 임시 확인용, Task 105에서 뺌)
  // headers: {
  //   'Content-Security-Policy':
  //     "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self'; connect-src 'self'; " +
  //     "object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'",
  // },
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
  },
  test: {
    // API 공통부와 순수 함수만 시험하므로 브라우저 환경(jsdom)은 쓰지 않는다
    environment: 'node',
    include: ['src/**/*.test.ts'],
  },
})
