# Ollama 모델 후보 속도 측정 (ROADMAP Task 012)

노트북 서버에서 Ollama를 호스트 포트 없이 띄우고 `qwen3:8b`, `gemma4:e4b`의 처리 시간을 같은 한국어 기술 글로 잰다. 0단계 실험용이며 운영 Compose가 아니다. 디스크는 모델 두 개로 약 12GB를 쓴다(Docker Desktop 디스크 여유를 먼저 확인한다).

## 준비

- 한국어 기술 글을 UTF-8 텍스트로 `infra/stage0/ollama/article.txt`에 둔다(경로는 `-ArticlePath`로 바꿀 수 있다).
- `compose.yaml`의 `mem_limit`(기본 10g)·`cpus`(기본 6)는 PRD에 수치가 없어 측정용 임시값이다. 바꾸려면 `$env:OLLAMA_MEM_LIMIT = "12g"`, `$env:OLLAMA_CPUS = "4"`처럼 실행 전에 지정한다.

## 실행 순서 (노트북 서버, PowerShell, 사용자 허락 후)

```powershell
cd infra\stage0\ollama

# 1. 컨테이너 기동 (healthy가 될 때까지 기다린다)
docker compose up -d --wait

# 2. 모델 내려받기 (시간이 걸린다. 첫 다운로드는 측정 대상이 아니다)
docker exec ollama-stage0 ollama pull qwen3:8b
docker exec ollama-stage0 ollama pull gemma4:e4b

# 3. 측정 (모델별 첫 실행과 두 번째 실행)
powershell -ExecutionPolicy Bypass -File .\bench.ps1 -ArticlePath .\article.txt   # 실행 정책은 바꾸지 않고 이번 실행에만 허용

# 4. 종료. 모델 볼륨은 남긴다
docker compose down
```

- 볼륨까지 지우려면(모델 약 12GB 삭제): `docker compose down -v`
- 결과는 `results\<날짜-시각>\`에 저장된다(`.gitignore` 대상): `results.csv`, 응답 JSON, 모델별 요약 텍스트(`*-summary.txt`).

## 읽는 법

- 시간은 초 단위로 변환한 값이다(API는 나노초). `TokPerSec` = `EvalTok / Eval_s`.
- 첫 실행(`Run=1`)은 `Load_s`에 모델 로딩 시간이 들어간다. 두 번째 실행은 이미 로드된 상태라 `Load_s`가 거의 0이다. 두 번째 실행은 프롬프트 캐시를 쓸 수 있어 `PromptEval_s`가 짧아질 수 있다.
- `WARN`이 나오면(`done_reason`, 토큰이 `num_ctx` 이상) 입력이 잘렸을 수 있으니 `-NumCtx`를 키워 다시 잰다.
- 한국어 요약 품질 비교는 Task 072에서 `*-summary.txt`를 사용한다.
