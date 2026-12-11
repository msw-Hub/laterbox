# 가이드: Task 012 AI 모델 2개 내려받아 속도 재기

이 문서는 ROADMAP Task 012를 개발자가 혼자 끝낼 수 있게 정리한 것이다. 노트북에서 Ollama(AI 모델 실행 프로그램)를 Docker 컨테이너로 띄우고, 후보 모델 2개가 같은 한국어 글을 요약하는 데 얼마나 걸리는지 잰다.

- 근거: PRD IC-03(Ollama 컨테이너: 호스트 포트 미공개, 모델은 named volume), 6.3(모델), 10장 0단계, ROADMAP Task 011(후보 `qwen3:8b`, `gemma4:e4b`)
- 어디서: **노트북**
- 준비물: Task 007(노트북 Docker), 디스크 여유 약 12GB 이상(2026-12-11 개발자 확인: 노트북 C 드라이브 여유 약 790GB, `Get-PSDrive C`)
- 걸리는 시간: 모델 내려받기 20~60분(인터넷 속도에 따라) + 측정 10~30분
- 설정 파일: `infra/stage0/ollama/` (`compose.yaml`, `bench.ps1`, `README.md`)

**개념 한 줄**: Ollama는 AI 모델을 내 컴퓨터에서 돌리는 프로그램이다. 모델 파일은 컨테이너를 지워도 남도록 볼륨(보관함)에 둔다(`architecture-and-concepts.md` 4.4절). 외부 유료 AI를 쓰지 않으므로 요금이 들지 않는다.

**측정하는 것**: 모델을 불러오는 시간, 글을 읽는 시간, 요약을 쓰는 속도(초당 토큰). 한국어 요약 결과도 파일로 남겨 5단계(Task 072)에서 품질을 비교한다. **최종 모델은 지금 정하지 않는다.**

---

## 1. 준비 (노트북)

1. 개발 PC의 `infra/stage0/ollama` 폴더를 노트북 `C:\laterbox-stage0\ollama`로 복사한다(Task 008과 같은 방법).
2. 요약시킬 **한국어 기술 글 하나**를 고른다. 실제로 저장해 둘 만한 블로그 글이면 된다(너무 짧지 않게, 화면 두세 장 분량).
   - 글 본문만 복사해 메모장에 붙이고, `C:\laterbox-stage0\ollama\article.txt`로 저장한다.
   - 메모장 저장 창의 인코딩이 **UTF-8**인지 본다(Windows 11 메모장 기본값).
3. Docker Desktop을 켜고 Engine running을 기다린다.

## 2. Ollama 띄우고 모델 받기

```powershell
cd C:\laterbox-stage0\ollama

# 1. Ollama 컨테이너를 띄운다 (준비될 때까지 기다린다)
docker compose up -d --wait

# 2. 모델 두 개를 내려받는다 (오래 걸린다. 진행률이 표시된다)
docker exec ollama-stage0 ollama pull qwen3:8b
docker exec ollama-stage0 ollama pull gemma4:e4b

# 3. 받았는지 확인한다 (두 모델이 목록에 보여야 한다)
docker exec ollama-stage0 ollama list
docker volume ls
```
- `docker volume ls`에 `ollama` 이름이 들어간 볼륨이 보이면 모델이 볼륨에 저장된 것이다(완료 기준의 하나).
- 포트를 열지 않았으므로 노트북 밖에서는 Ollama에 접속할 수 없다. 정상이다.

## 3. 속도 재기

```powershell
cd C:\laterbox-stage0\ollama
powershell -ExecutionPolicy Bypass -File .\bench.ps1 -ArticlePath .\article.txt
```
- `-ExecutionPolicy Bypass`는 **이번 실행에만** 스크립트 실행을 허용한다. 노트북의 실행 정책 설정은 바꾸지 않는다.
- 스크립트는 모델마다 두 번 요약시킨다. 첫 번째는 모델을 불러오는 시간까지 포함하고, 두 번째는 이미 불러온 상태다.
- 끝나면 화면에 표가 나오고, `results\<날짜-시각>\` 폴더에 결과가 저장된다.

**표 읽는 법**
| 열 | 뜻 |
|---|---|
| `Load_s` | 모델을 메모리에 불러온 시간(초). 첫 실행에서 크다 |
| `PromptTok`, `PromptEval_s` | 입력 글의 길이(토큰)와 읽는 데 걸린 시간 |
| `EvalTok`, `Eval_s` | 요약 길이(토큰)와 쓰는 데 걸린 시간 |
| `TokPerSec` | 초당 몇 토큰을 쓰는지. **클수록 빠르다** |
| `Total_s` | 전체 시간 |

- 토큰은 AI가 글을 자르는 단위다. 한국어는 대략 한 글자~한 단어 사이로 생각하면 된다.
- `WARN`이 나오면 입력 글이 너무 길어 잘렸을 수 있다. 더 짧은 글로 하거나 Claude에게 알린다.

## 4. 끄기

```powershell
docker compose down
```
- 모델은 볼륨에 남는다(5단계에서 다시 쓴다). 디스크를 비우려면 `docker compose down -v`(모델 약 12GB 삭제, 다시 받으려면 2절 반복).

## 5. 막혔을 때

| 증상 | 확인할 것 |
|---|---|
| `up --wait`가 오래 걸리거나 unhealthy | `docker compose logs ollama --tail 30`을 Claude에게 알린다 |
| `ollama pull`이 모델을 찾지 못한다 | 모델 이름 철자. 계속되면 Claude에게 알린다(Ollama 라이브러리의 이름이 바뀌었을 수 있다) |
| `bench.ps1`이 "입력 글 파일이 없습니다" | `article.txt`가 `C:\laterbox-stage0\ollama`에 있는지, `.txt.txt`가 되지 않았는지 |
| `bench.ps1`이 "호출 실패" | `results\` 폴더의 오류 로그를 Claude에게 알린다. 응답 파일 쓰기 권한 문제일 수 있다(미확인) |
| 측정 중 노트북이 매우 느려진다 | 정상이다(AI가 CPU를 많이 쓴다). 측정 중에는 다른 작업을 줄인다 |

## 6. 기록할 것 (DEVLOG)

결과를 Claude에게 알려 주면 DEVLOG에 정리한다.

- `bench.ps1` 결과 표(그대로 붙여 주면 된다), 입력 글의 대략 길이
- 측정할 때 노트북 상태(충전기 연결, 전용 전원 옵션 여부)
- 요약 결과 파일(`*-summary.txt`)은 Task 072에서 쓰므로 지우지 않는다
- **적지 않는 것**: 개인정보가 들어간 글을 입력으로 쓰지 않는다

## 출처

- Ollama Docker 실행(named volume `/root/.ollama`), `ollama pull`·`ollama list`: https://github.com/ollama/ollama/blob/main/docs/docker.mdx (context7 `/ollama/ollama`, 2026-12-11 확인)
- `/api/generate`의 `stream`·`think`·`keep_alive`와 응답 시간 필드(나노초): https://docs.ollama.com/api/generate (context7 `/websites/ollama_api`, 2026-12-11 확인)
- 이미지 태그(`ollama/ollama:0.40.21`, `curlimages/curl:8.24.0`): GitHub 릴리스와 Docker Hub 태그 목록, 2026-12-11 확인
- `compose.yaml`의 `mem_limit`(10g), `cpus`(6), `OLLAMA_KEEP_ALIVE`(10m)는 PRD에 수치가 없어 **측정용 임시값**이다. 최종값은 5단계 측정으로 정한다.
- 미확인: 이미지 안의 `ollama` 명령으로 상태 확인이 되는지, `gemma4:e4b`의 `think:false` 동작, 실제 디스크 크기. 노트북에서 처음 실행할 때 확인된다.
