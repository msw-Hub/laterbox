# infra/stage0

0단계(Task 008·009) 임시 구성이다. 본 서비스 Compose(Task 021)와 별개이며, 호스트 포트를 열지 않는다.

본 서비스 배포는 `infra/docker-compose.yml`의 `server` profile로 옮겼다(Task 081). 이 폴더는 0단계 기록용으로 남긴다.

## 파일

| 파일 | 역할 |
|---|---|
| `compose.yaml` | `test-web`, `cloudflared`, `admin-test`, `tailscale` 4개 서비스 |
| `.env.example` | 필요한 변수 이름. 복사해 `.env`를 만들고 값을 채운다(`.env`는 커밋 금지) |
| `test-web/index.html` | 공개 테스트 페이지 |
| `tailscale/serve.json` | `tailscale serve` 설정(`admin-test`의 8080을 tailnet에만 공개) |

## 실행과 종료

저장소 루트에서 실행한다. `.env`는 `infra/stage0/`에 둔다.

```powershell
docker compose -f infra/stage0/compose.yaml --env-file infra/stage0/.env up -d                  # Task 008: 테스트 페이지 + cloudflared
docker compose -f infra/stage0/compose.yaml --env-file infra/stage0/.env --profile admin up -d  # Task 009: Tailscale + 관리 테스트 서버까지
docker compose -f infra/stage0/compose.yaml --profile admin down  # 모두 내리기(profile을 붙여야 Tailscale 쪽도 내려간다)
```

## 노트북에서 할 일

Cloudflare 터널 생성, Tailscale auth key 발급, 접속 확인 순서는 개발자 가이드(`docs/guides/setup-008`, `setup-009`)를 따른다.
