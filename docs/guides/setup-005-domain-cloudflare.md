# 가이드: Task 005 도메인 구매와 Cloudflare 등록

이 문서는 ROADMAP Task 005를 개발자가 혼자 끝낼 수 있게 순서대로 정리한 것이다. 결과는 외부에 서비스를 공개할 고정 주소(예: `laterbox.dev`)이고, 이 주소는 Task 008(Cloudflare Tunnel)에서 노트북 서버와 연결된다.

- 근거: PRD IC-08(도메인 + Cloudflare Tunnel), 1.3(도메인 비용이 이 프로젝트의 유일한 비용)
- 어디서: 아무 PC의 브라우저 (개발 PC 권장)
- 걸리는 시간: 구매 10~20분. 다른 곳에서 사면 네임서버 반영에 최대 하루

---

## 1. 먼저 정할 것: 어디서 살까

| 방법 | 장점 | 단점 |
|---|---|---|
| **A. Cloudflare에서 바로 구매 (추천)** | 원가에 가까운 가격, 네임서버 설정이 자동(따로 바꿀 필요 없음) | 지원하지 않는 최상위 도메인이 있다. 검색 결과에 안 나오면 Cloudflare에서는 살 수 없다 |
| B. 다른 등록 업체(가비아 등)에서 구매 후 Cloudflare에 연결 | `.kr` 등 선택지가 넓다 | 등록 업체에서 네임서버를 직접 바꿔야 하고 반영을 기다려야 한다 |

Cloudflare에서 산 도메인은 Cloudflare 네임서버만 쓸 수 있다(다른 DNS로 옮기려면 도메인 이전이 필요). 이 프로젝트는 Cloudflare Tunnel을 쓰므로 문제가 없다.

**도메인 이름 고르기 팁**
- 짧고 영문 소문자·숫자·하이픈만. 한글 도메인(IDN)은 Cloudflare가 지원하지 않는다.
- 포트폴리오에 적을 주소이므로 프로젝트 이름과 비슷하게(예: `laterbox` + `.dev`/`.app`/`.com`).
- 갱신 가격도 확인한다. 첫해만 싼 도메인이 있다.

## 2. 방법 A: Cloudflare에서 구매

1. https://dash.cloudflare.com 에 가입하거나 로그인한다.
2. **계정 이메일 인증을 먼저 끝낸다.** 인증되지 않은 계정은 도메인을 등록할 수 없다.
3. 대시보드 왼쪽 메뉴에서 **Domain Registration → Register Domains**(도메인 등록)로 간다.
4. 원하는 이름을 검색하고, 결과에서 원하는 도메인의 **Purchase**를 누른다. 목록에 없으면 Cloudflare에서는 등록할 수 없는 것이다.
5. 등록 기간(보통 1년), **자동 갱신(Auto-renew) 켜기**를 확인한다. 자동 갱신을 끄면 만료 시 서비스 주소가 사라진다.
6. 연락처(등록자 정보)를 입력한다. **영문(ASCII)으로만** 입력해야 한다. 공개 WHOIS에서는 개인정보가 가려진다(레지스트리가 허용하는 경우).
7. 결제를 마치면 확인 메일이 온다.
8. **등록자 이메일 인증 메일이 오면 반드시 인증한다.** 인증하지 않으면 Cloudflare가 네임서버를 임시 주차(parking) 네임서버로 바꿔 도메인이 동작하지 않는다.

> DNS 레코드는 아직 만들지 않는다. Task 008에서 Cloudflare Tunnel을 만들 때 필요한 레코드가 함께 만들어진다.

## 3. 방법 B: 다른 곳에서 산 도메인을 Cloudflare에 연결

1. 등록 업체에서 도메인을 산다.
2. Cloudflare 대시보드에서 **Add a domain**(사이트 추가) → 도메인 입력 → **Free 요금제** 선택.
3. Cloudflare가 보여 주는 **네임서버 2개**(예: `xxx.ns.cloudflare.com`)를 적어 둔다.
4. 등록 업체 관리 화면에서 **DNSSEC이 켜져 있으면 먼저 끈다.** 켜진 채로 네임서버를 바꾸면 도메인이 접속 불가 상태가 될 수 있다.
5. 등록 업체에서 네임서버를 3번의 두 개로 바꾼다.
6. Cloudflare 대시보드에서 도메인 상태가 **Active**가 될 때까지 기다린다(보통 몇 시간, 최대 하루).

## 4. 제대로 됐는지 확인

1. Cloudflare 대시보드에서 도메인 상태가 **Active**인지 본다.
2. 개발 PC PowerShell에서 네임서버를 확인한다. 결과의 `NameHost`가 `*.ns.cloudflare.com`이면 된다.
   ```powershell
   Resolve-DnsName -Name <내도메인> -Type NS
   ```
3. 방법 A라면 대시보드의 등록 도메인 관리 화면에서 만료일과 자동 갱신 상태를 확인한다.

## 5. 막혔을 때

| 증상 | 확인할 것 |
|---|---|
| 등록 버튼이 안 눌린다 | 계정 이메일 인증 여부 |
| 원하는 도메인이 검색에 안 나온다 | 이미 팔렸거나 Cloudflare가 그 최상위 도메인을 지원하지 않음 → 다른 이름 또는 방법 B |
| 며칠 뒤 도메인이 갑자기 안 열린다 | 등록자 이메일 인증을 안 해서 주차 네임서버로 바뀐 경우. 메일함(스팸함 포함)에서 인증 메일 확인 |
| 방법 B에서 Active가 안 된다 | 등록 업체의 네임서버 변경이 저장됐는지, DNSSEC이 꺼졌는지, `Resolve-DnsName` 결과 |

## 6. 기록할 것 (DEVLOG, Task 016에서 생성)

결과를 Claude에게 알려 주면 DEVLOG에 정리한다.

- 도메인 이름, 구매처(A/B), 등록 기간, 자동 갱신 여부, 연간 비용
- 확인 결과: 대시보드 Active 여부, `Resolve-DnsName` 결과의 네임서버 이름
- **적지 않는 것**: Cloudflare 계정 이메일·비밀번호, 결제 정보, 등록자 연락처

## 출처

- Cloudflare Registrar 도메인 등록: https://developers.cloudflare.com/registrar/get-started/register-domain/
- 네임서버 변경(Full setup)과 Registrar 자동 설정: https://developers.cloudflare.com/dns/zone-setups/full-setup/setup/
- Registrar FAQ(네임서버, 이메일 인증): https://developers.cloudflare.com/registrar/faq/
- 대시보드 메뉴 이름은 2026-12-11 기준 문서에서 확인했다. 화면 배치가 다르면 대시보드 검색창에 "Register domains"를 입력한다.
