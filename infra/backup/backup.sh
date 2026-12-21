#!/usr/bin/env bash
# DB를 덤프해 바로 age 공개키로 잠근 파일 하나를 /backups에 만든다(PRD 7.1 3항, Task 085).
# 평문 덤프는 파일로 남기지 않고 파이프로만 넘긴다. 어느 단계든 실패하면 반쪽 파일을 지우고 0이 아닌 코드로 끝난다.
# 성공하면 만든 파일 이름 한 줄만 표준 출력에 쓴다. 백업 스크립트(Task 086)는 이 이름의 파일 하나만 NAS로 올린다.
# 진행 로그는 모두 표준 오류로 보낸다. 비밀번호·공개키 값은 출력하지 않는다(SEC-08). set -x를 쓰지 않는다.
set -euo pipefail

partial=""   # 만들고 있는 파일(.partial). 끝까지 성공하면 비운다
pipe_pid=""  # 덤프·암호화를 돌리는 하위 셸의 PID. 기다리는 동안만 값이 있다

# 끝날 때 반쪽 파일을 지우고, 원래 종료 코드를 그대로 돌려준다
cleanup() {
  local status=$?
  if [[ -n "$partial" && -e "$partial" ]]; then
    rm -f -- "$partial" || true
  fi
  exit "$status"
}
trap cleanup EXIT
# 정지 신호를 받으면 덤프·암호화를 멈추게 하고 exit로 끝내 위 정리(EXIT)를 거치게 한다.
# bash는 신호로 끝날 때 EXIT 트랩을 돌리지 않고, 앞에서 도는 명령이 끝날 때까지 신호 처리를 미룬다.
# 그래서 덤프는 뒤에서 돌리고 wait로 기다린다(wait 중에는 신호를 바로 처리한다, 3단계)
on_signal() {
  local code=$1
  trap '' INT TERM
  if [[ -n "$pipe_pid" ]]; then
    # 같은 프로세스 그룹(pg_dump, age 포함)에 TERM을 보낸다. 이 셸은 바로 위에서 무시하도록 했다
    kill -TERM 0 2>/dev/null || true
    wait "$pipe_pid" 2>/dev/null || true
  fi
  exit "$code"
}
trap 'on_signal 130' INT
trap 'on_signal 143' TERM

log() {
  printf '[backup] %s\n' "$1" >&2
}

# 1. 공개키 모양을 확인한다. 틀리면 값을 보이지 않고 멈춘다(개인키를 잘못 넣었을 때 로그에 남지 않게)
recipient="${BACKUP_AGE_RECIPIENT:-}"
if [[ ! "$recipient" =~ ^age1[0-9a-z]+$ ]]; then
  log "공개키(BACKUP_AGE_RECIPIENT)가 비었거나 age 공개키 모양이 아닙니다. 값은 출력하지 않습니다"
  exit 2
fi
if [[ -z "${DB_USERNAME:-}" ]]; then
  log "DB_USERNAME이 비었습니다"
  exit 2
fi

# 2. 파일 이름을 정한다. 시각은 한국 시간(TZ=Asia/Seoul)이고, 같은 이름이 있으면 덮어쓰지 않고 멈춘다
out_dir="/backups"
if [[ ! -d "$out_dir" || ! -w "$out_dir" ]]; then
  log "백업 폴더(/backups)가 없거나 쓸 수 없습니다"
  exit 3
fi
final="$out_dir/laterbox-$(date +%Y%m%d-%H%M%S).dump.age"
if [[ -e "$final" || -e "$final.partial" ]]; then
  log "같은 이름의 백업 파일이 이미 있습니다: $(basename "$final")"
  exit 3
fi
partial="$final.partial"

# 3. 덤프를 뽑아 바로 잠근다.
#    세션 표는 구조만 남기고 데이터는 뺀다. 복구한 뒤 옛 로그인이 되살아나지 않게 하기 위해서다(ROADMAP R-52).
#    접속은 10초, 표 잠금은 60초까지만 기다린다. 공개키는 명령 인자 대신 파일 설명자로 넘겨 프로세스 목록에 보이지 않게 한다.
#    pipefail 때문에 pg_dump가 실패하면 age가 정상 종료해도 하위 셸 전체가 실패로 끝나고, wait가 그 코드를 받아 set -e로 멈춘다
log "덤프와 암호화를 시작합니다"
export PGCONNECT_TIMEOUT=10
(
  pg_dump --format=custom --host=db --dbname=laterbox --username="$DB_USERNAME" --no-password \
      --lock-wait-timeout=60s \
      --exclude-table-data=public.spring_session \
      --exclude-table-data=public.spring_session_attributes \
    | age -R <(printf '%s\n' "$recipient") -o "$partial"
) &
pipe_pid=$!
wait "$pipe_pid"
pipe_pid=""

# 4. 빈 파일이 아닌지 확인하고 최종 이름으로 바꾼다
if [[ ! -s "$partial" ]]; then
  log "암호화 파일이 비어 있습니다"
  exit 4
fi
mv -- "$partial" "$final"
partial=""

log "끝났습니다: $(basename "$final") ($(stat -c %s "$final") 바이트)"
printf '%s\n' "$(basename "$final")"
