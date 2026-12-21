#!/usr/bin/env bash
#
# 새로 추가된 줄과 파일 이름에서 비밀 값과 집 네트워크 정보를 찾는다.
# 찾으면 종류와 위치만 출력하고(값은 출력하지 않는다) 종료 코드 1로 끝난다.
#
# 사용법
#   infra/scripts/check-secrets.sh --staged                    커밋 전 (.githooks/pre-commit)
#   infra/scripts/check-secrets.sh --range origin/develop...HEAD  브랜치 전체 (CI)
#
# 오탐이면 그 줄에 secret-scan:allow 를 적는다(마크다운은 <!-- secret-scan:allow -->).
# 저장소에 적을 수 없는 낱말(NAS 이름, 계정 이름 등)은 .git/info/secret-words.txt에
# 한 줄에 하나씩 적는다. 커밋되지 않는 로컬 파일이고, 없으면 건너뛴다.

set -euo pipefail

# 한글 옆에 붙은 값도 찾고 깨진 문자가 있어도 멈추지 않게 바이트 단위로 비교한다
export LC_ALL=C

case "${1:-}" in
  --staged) diff_target=(--cached) ;;
  --range)  diff_target=("${2:?비교 범위가 필요합니다 (예: origin/develop...HEAD)}") ;;
  *) echo "사용법: $0 --staged | --range <기준>...<대상>" >&2; exit 2 ;;
esac

found=0

# 검사할 diff를 사용자 git 설정과 관계없이 같은 모양으로 출력한다
read_diff() {
  git -c core.quotepath=false diff --no-color --no-ext-diff --no-textconv \
    --src-prefix=a/ --dst-prefix=b/ --diff-filter=ACMR "$@" "${diff_target[@]}"
}

# 걸린 항목의 종류와 위치를 출력한다
report() {
  [ -n "$2" ] || return 0
  found=1
  while IFS= read -r location; do
    echo "  [$1] $location" >&2
  done <<< "$2"
}

# grep과 같지만 "일치 없음"(1)은 정상으로 보고, 실제 오류(2 이상)만 실패로 넘긴다
search() {
  grep -a "$@" || [ $? -eq 1 ]
}

# "파일:줄:내용" 목록에서 패턴에 걸린 줄을 찾아 위치만 보고한다
check() {
  local label="$1" locations
  shift
  locations=$(search "$@" <<< "$lines" | cut -d: -f1,2)
  report "$label" "$locations"
}

# 1. 커밋하면 안 되는 파일을 이름으로 찾는다
names=$(read_diff --name-only)
blocked=$(search -iE '(^|/)(\.env(\..+)?|[^/]*\.env|\.envrc|[^/]*\.(key|pem|p12|pfx|jks|age|dump|backup)|age-key[^/]*\.txt|id_(rsa|ed25519))$' <<< "$names" \
  | search -vE '(^|/)\.env\.example$')
report "커밋 금지 파일" "$blocked"

# 2. 추가된 줄만 "파일:줄:내용"으로 바꾼다
#    left는 이 묶음에서 남은 추가 줄 수다. 내용이 "++"로 시작하는 줄을 파일 머리글로 착각하지 않게 한다
added=$(read_diff -U0 | awk '
  left > 0 && /^\+/ { print file ":" line ":" substr($0, 2); line++; left--; next }
  /^\+\+\+ b\//     { file = substr($0, 7); sub(/\t$/, "", file); next }
  /^@@ /            { split($3, part, ","); line = substr(part[1], 2) + 0
                      left = ($3 ~ /,/) ? part[2] + 0 : 1 }
')

# 3. 허용 표시가 있는 줄을 빼고, 공개해도 되는 값은 지운다
#    (로컬·공개 DNS·문서용 주소, SSRF 테스트에 쓰는 대표 사설 주소, 예시 메일과 예시 인증 정보)
lines=$(search -v 'secret-scan:allow' <<< "$added" | sed -E '
  s/\b(127\.0\.0\.[0-9]+|0\.0\.0\.0|1\.1\.1\.1|8\.8\.8\.8|169\.254\.169\.254)\b//g
  s/\b(192\.0\.2|198\.51\.100|203\.0\.113)\.[0-9]+\b//g
  s/\b(10\.0\.0\.[01]|172\.16\.0\.[01]|192\.168\.[01]\.[01]|100\.64\.0\.[01])\b//g
  s/[A-Za-z0-9._%+-]+@([A-Za-z0-9-]+\.)*example\.(com|org|net)\b//g
  s/\b(git@github\.com|noreply@anthropic\.com)\b//g
  s#://user:pass(word)?@#://#g # secret-scan:allow
')

# 4. 비밀 값
check "개인키" -E 'BEGIN [A-Z ]*PRIVATE KEY|AGE-SECRET-KEY-(PQ-)?1[0-9A-Z]{10,}'
check "토큰" -E '\b(gh[pousr]_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,}|sk-[A-Za-z0-9_-]{20,}|AKIA[0-9A-Z]{16}|AIza[A-Za-z0-9_-]{35}|tskey-[a-z]+-[A-Za-z0-9]+|eyJ[A-Za-z0-9_-]{10,}\.eyJ[A-Za-z0-9_-]{10,}|eyJ[A-Za-z0-9_+/-]{30,}|discord(app)?\.com/api/(v[0-9]+/)?webhooks/[0-9]{15,}/[A-Za-z0-9_-]{20,})'
check "URL 속 인증 정보" -E '://[^][:space:]/:@<>${}"'\'']+:[^][:space:]/@<>${}"'\'']+@'
# 자바·타입스크립트 코드는 변수 대입과 구분하기 어려워 설정·스크립트 파일만 본다
check "설정 파일의 비밀번호·키" -iE '^[^:]*\.(ya?ml|properties|toml|json|env|example|sh|ps1):[0-9]+:.*(password|passwd|secret|token|api[_-]?key)["'\'']?[[:space:]]*[:=][[:space:]]*["'\'']?[A-Za-z0-9!@#%^&*_+/.-]{6,}'

# 5. 집 네트워크와 개인 정보 (잠금 파일과 SVG는 숫자·메일이 많아 주소와 메일 검사에서 뺀다)
all_lines="$lines"
lines=$(search -vE '^[^:]*(package-lock\.json|\.svg):' <<< "$all_lines")
octet='(25[0-5]|2[0-4][0-9]|1[0-9][0-9]|[1-9]?[0-9])'
check "IP 주소" -E "(^|[^0-9.])$octet\.$octet\.$octet\.$octet([^0-9.]|\.[^0-9]|\.?$)"
check "이메일" -iE '[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)*\.(com|net|org|kr|io|dev|me)\b'
lines="$all_lines"
check "외부 접속 주소" -iE '[a-z0-9-]+\.(ts\.net|synology\.me|myds\.me|diskstation\.me|duckdns\.org|iptime\.org|quickconnect\.to)\b|quickconnect\.to/[a-z0-9]'
check "Windows SID" -E 'S-1-5-21-[0-9]+'

# 6. 로컬 낱말 목록 (worktree가 함께 쓰는 .git 폴더에 둔다. 빈 줄은 모든 줄에 걸리므로 뺀다)
words_file="$(git rev-parse --git-common-dir)/info/secret-words.txt"
if [ -f "$words_file" ]; then
  words=$(sed -e 's/^\xEF\xBB\xBF//' -e 's/\r$//' "$words_file" | search -vE '^[[:space:]]*(#|$)')
  if [ -n "$words" ]; then
    check "로컬 금지 낱말" -iF -e "$words"
  fi
fi

# 7. 결과를 알린다
if [ "$found" -ne 0 ]; then
  echo "비밀 값이나 집 네트워크 정보로 보이는 내용이 있어 멈췄습니다. 위 위치를 확인해 주세요." >&2
  echo "오탐이면 그 줄에 secret-scan:allow 를 적습니다." >&2
  exit 1
fi
echo "비밀 값 검사 통과"
