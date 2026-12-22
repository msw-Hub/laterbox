# 3단계 SSRF 방어 코드 흐름 (요청 순서대로 읽기)

3단계에서 만든 SSRF 방어(서버가 남의 주소를 대신 열어 주다가 내부망에 들어가는 공격 막기)를 **요청이 들어와 연결이 열리는 순서**로 따라간다. 2026-12-16에 처음 썼고, 2026-12-22에 지금 코드와 다시 대조했다. 설명 문서이며 근거 문서는 아니다(근거는 PRD 5.2와 `docs/guides/ssrf-scenarios.md`).

SSRF가 무엇이고 왜 막는지는 `docs/guides/ssrf-scenarios.md` 1~3절에 있다. 이 문서는 "코드가 어떤 순서로 막는가"만 다룬다.

두 번으로 나뉘어 실행된다. 흐름 1은 저장 요청 안에서, 흐름 2~6은 나중에 워커가 그 글을 수집할 때 돈다.

```text
저장 요청 → ArticleSaveService.save → 흐름 1 → 작업 등록
   (최대 5초 뒤)
JobWorker.runOnce → ExtractJobHandler.handle → SafeHttpClient.fetch → 흐름 2~6
```

예시는 둘로 통일한다.

```text
정상: 회원 "reader1"이 https://blog.example/post?id=3 저장  (blog.example → 93.184.216.34, 공인 주소 예시)   // secret-scan:allow 예시 주소
공격: 회원 "reader1"이 http://evil.example/ 저장           (evil.example은 302로 http://169.254.169.254/ 에 보낸다)
```

| 흐름 | 무엇 | 막는 겹 |
|---|---|---|
| 1 | 저장 API의 주소 검사 (저장 순간, 400) | 1겹: 형식·IP 표기 |
| 2 | 수집 한 번: `SafeHttpClient.fetch` 전체 순서 | 모든 겹을 부르는 입구 |
| 3 | DNS 조회 검사: `SafeDns` | 2겹: DNS 응답 |
| 4 | 연결 직전 검사: `SafeSocketFactory` | 3겹: 실제 연결 IP·포트 |
| 5 | 리다이렉트를 직접 따라가기 | 1~3겹을 단계마다 반복 |
| 6 | 응답 읽기: 형식·크기·시간 | 4겹: 응답 제한 |

모든 겹이 같은 판정 하나를 쓴다: **`AddressClassifier.isBlocked`**(이 IP로 연결해도 되는가). 그래서 먼저 그것부터 본다.

---

## 공통 부품: 주소 분류기 `AddressClassifier`

**누가 무엇을 하나**: IP 주소 하나를 받아 "연결 금지"인지 답한다. 출입 금지 구역 목록을 들고 있는 경비원이다.

| 입력 | 판정 방식 | 결과 |
|---|---|---|
| IPv4 4바이트 (`93.184.216.34`) | 막는 대역 15개(`BLOCKED_V4`)에 들어가는지 비교 | 어디에도 안 들어감 → `false`(허용) | <!-- secret-scan:allow 예시 주소 -->
| IPv4 (`169.254.169.254`) | `169.254.0.0/16`(링크 로컬)에 들어감 | `true`(차단) | <!-- secret-scan:allow 예시 주소 -->
| IPv6 16바이트 (`::1`) | 허용 범위 `2000::/3`(전역 유니캐스트) 밖 | `true` |
| IPv6 (`2606:4700::1111`) | `2000::/3` 안, 특수 대역 4개(`BLOCKED_V6_IN_GLOBAL`) 밖 | `false` |
| 없음(null)·길이가 4도 16도 아님 | 판정할 수 없으면 막는 쪽 | `true` |

- 대역 비교는 `Cidr.matches`가 한다. 앞에서부터 `prefixLength` 비트가 같은지 바이트 단위로 본다(예: `/12`면 1바이트 통째 + 다음 바이트 앞 4비트).
- IPv6를 "막을 것 나열"이 아니라 "허용할 것만 열기"로 한 이유는 결정 D2다. 나열은 빠뜨리기 쉽다.
- Java 함정: `InetAddress`는 `::ffff:8.8.8.8`을 IPv4 `8.8.8.8`로 바꿔 넘긴다. 그래서 이 표기는 분류기가 아니라 주소 글자를 볼 때(흐름 1의 `checkIpv6`) 따로 막는다(결정 D1).

---

## 흐름 1. 저장 API의 주소 검사 (저장 순간)

**누가 무엇을 하나**: reader1이 저장 버튼을 누르면, 서버는 DB에 넣기 전에 주소 모양만 보고 "명백히 위험한 주소"를 400으로 돌려보낸다. 우편물 접수 창구에서 주소란에 "우리 회사 금고실"이라고 적힌 것은 받지 않는 것과 같다. 도메인이 실제로 어디를 가리키는지는 여기서 묻지 않는다(묻는 순간과 연결하는 순간이 달라 의미가 없다. 흐름 3에서 본다).

값 예시: `POST /api/articles {"url": "http://2130706433/"}` (10진수 한 덩어리로 쓴 127.0.0.1)

| 순서 | 파일(클래스.메서드) | 일어나는 일 | 다음으로 넘기는 것 |
|---|---|---|---|
| 1 | `ArticleSaveService.save` (2단계 흐름 5와 같음) | 저장 흐름 맨 앞에서 주소 검사를 부른다 | `SaveUrlValidator.validate("http://2130706433/")` |
| 2 | `SaveUrlValidator.validate` 1번 | `java.net.URI`로 푼다. 스킴·호스트가 없으면 400 | `uri.getScheme()="http"`, `getHost()="2130706433"`, `getPort()=-1` |
| 3 | `SaveUrlValidator.validate` 2번 → `TargetUrlPolicy.isAllowedSchemeAndPort("http", -1)` | http는 80만, https는 443만(결정 D4). 포트를 안 적으면 -1이라 통과 | `true` |
| 4 | `SaveUrlValidator.validate` 2번 | 사용자 정보(`user@`)가 있으면 400. 호스트 255자 초과면 400 | 다음 |
| 5 | `SaveUrlValidator.validate` 3번 → `TargetUrlPolicy.checkHost("2130706433", CLASSIFIER)` | 호스트 글자를 판정한다(아래 표) | `MALFORMED` |
| 6 | `SaveUrlValidator.validate` 3번 | `BLOCKED`나 `MALFORMED`면 **여기서 400 `INVALID_URL`**. 응답에는 이유를 쓰지 않고 로그용 설명에만 남긴다(API.md) | 예외 → `GlobalExceptionHandler` |

`TargetUrlPolicy.checkHost`의 판정 순서(값은 위 예시와 다른 호스트들):

| 단계 | 하는 일 | 예 |
|---|---|---|
| 1 | 비어 있으면 `MALFORMED` | `""` |
| 2 | `[`로 시작하거나 `:`가 있으면 IPv6로 보고 `checkIpv6` | `[::1]`, `::1`(OkHttp는 대괄호를 뗀다) |
| 2-1 | `checkIpv6`: 닫는 `]` 없음, zone id(`%`), IPv6 글자가 아닌 문자 → `MALFORMED` | `[fe80::1%25eth0]`, `[example.com]` |
| 2-2 | 대괄호를 붙인 채 `InetAddress.getByName` → DNS를 묻지 않고 숫자로만 푼다 | `[::ffff:8.8.8.8]` → Java가 IPv4로 바꿔 줌 → **`BLOCKED`**(D1) |
| 2-3 | 나머지 IPv6는 분류기로 | `[::1]` → `BLOCKED`, `[2606:4700::1111]` → `PUBLIC_IP` |
| 3 | 끝 점 하나를 뗀다 | `127.0.0.1.` → `127.0.0.1` |
| 4 | `localhost`, `*.localhost` → `BLOCKED`(D3) | `LOCALHOST.` |
| 5 | 표준 IPv4(점 4개, 0~255, 앞에 0 없음)면 분류기로 | `127.0.0.1` → `BLOCKED`, `93.184.216.34` → `PUBLIC_IP` | <!-- secret-scan:allow 예시 주소 -->
| 6 | 숫자·16진수·점으로만 되어 있고 마지막 칸이 숫자로 시작하면 `MALFORMED` | `2130706433`, `0177.0.0.1`, `0x7f.0.0.1`, `127.1` |
| 7 | 나머지는 `DOMAIN`(흐름 3이 연결할 때 본다) | `blog.example`, `123.example.com` |

- 6번에서 표준이 아닌 표기를 **풀어서 판정하지 않고 표기 자체를 거부**하는 이유: 같은 글자를 해석기마다 다른 주소로 읽기 때문이다. 정상 사이트는 이런 표기를 쓰지 않는다.
- reader1의 정상 주소 `https://blog.example/post?id=3`은 3번(https, -1) 통과 → 7단계 `DOMAIN` → 저장된다(202).

---

## 흐름 2. 수집 한 번: `SafeHttpClient.fetch` 전체 순서

**누가 무엇을 하나**: 워커가 저장된 주소의 HTML을 가져올 때 부르는 유일한 입구다(`ExtractJobHandler.handle`의 2번이 부른다). 안에서 리다이렉트를 직접 따라가며 단계마다 다시 검사하고, 마지막에 HTML을 정해진 양까지만 읽는다. 택배 기사가 "다른 주소로 가 주세요" 쪽지를 받을 때마다 출입 금지 목록을 다시 확인하고, 전체 배달 시간은 15초로 정해 둔 것과 같다.

값 예시: 공격 주소 `http://evil.example/` → 302 `Location: http://169.254.169.254/`

```text
[1] HttpUrl로 풀기 ─ 빈 사용자 정보(http://@…)는 풀기 전에 INVALID_URL
[2] 마감 시각 = 지금 + 15초 (리다이렉트 전체가 나눠 씀)
반복 ┬[3] checkTarget(지금 주소)          ← 흐름 1과 같은 규칙, HttpUrl 기준
     ├[4] execute(지금 주소, 남은 시간)   ← 안에서 흐름 3(DNS)·흐름 4(소켓) [외부]
     ├[5] 301/302/303/307/308? ─ 예 → nextUrl → [3]으로 (최대 3번, 4번째는 INVALID_URL)
     ├[6] 2xx 아님? → 상태 코드별 실패 유형
     └[7] readBody ─ 흐름 6
```

| 순서 | 파일(클래스.메서드) | 일어나는 일 | 다음으로 넘기는 것 |
|---|---|---|---|
| 1 | `SafeHttpClient.fetch` 1번 | `hasUserInfoMark`로 빈 사용자 정보 표시를 먼저 막고, `HttpUrl.parse`로 푼다. 못 풀면 `INVALID_URL` | `current = http://evil.example/` |
| 2 | `SafeHttpClient.fetch` 2번 | `deadline = 지금 + 15초`(`laterbox.fetch.total-timeout`) | 반복 시작(redirects=0) |
| 3 | `SafeHttpClient.checkTarget` | 스킴·포트(D4), 사용자 정보, `TargetUrlPolicy.checkHost(url.host())`. `evil.example`은 `DOMAIN`이라 통과. `BLOCKED`/`MALFORMED`면 **`SSRF_BLOCKED`** | 통과 |
| 4 | `SafeHttpClient.execute` | 남은 시간을 이번 호출의 제한으로 걸고(`call.timeout()`) `call.execute()`. 이 안에서 OkHttp가 흐름 3·4를 부른다 [외부] | 응답 302 |
| 4-1 | `SafeHttpClient.execute` 3번 | 예외 바꾸기: `SsrfBlockedException`을 **먼저** 잡아 `SSRF_BLOCKED`, 나머지 `IOException`은 `NETWORK_ERROR`(재시도). 순서가 바뀌면 차단이 재시도로 잘못 분류된다 | — |
| 5 | `SafeHttpClient.fetch` 5번 → `nextUrl` | Location 없음 → `INVALID_URL`. 호스트 부분 `@` → `INVALID_URL`. `response.request().url().resolve(location)`으로 실제 요청과 같은 규칙으로 푼다 | `current = http://169.254.169.254/`, redirects=1 |
| 6 | 다시 `checkTarget` | `checkHost("169.254.169.254")` → 표준 IPv4 → 분류기 → 링크 로컬 차단 → **`SSRF_BLOCKED`**. 이 주소로는 연결 시도가 한 번도 없다 | 예외 → 부른 쪽 |

reader1의 정상 주소라면 4번에서 200 HTML이 오고, 6번(상태 코드) 통과, 7번 `readBody`(흐름 6)로 간다. 결과는 `FetchResult(finalUrl="https://blog.example/post?id=3", body=<HTML 바이트>, charset=UTF-8 또는 null)`.

---

## 흐름 3. DNS 조회 검사: `SafeDns.lookup`

**누가 무엇을 하나**: OkHttp가 `blog.example`에 연결하려고 "이 이름의 IP가 뭐야?"를 물을 때 대신 답한다. 전화번호부를 찾아 준 뒤, 적힌 번호 중 하나라도 내부 번호면 아예 안 알려 주는 안내원이다. IP로 적힌 주소(`http://93.184.216.34/`)에는 OkHttp가 이 단계를 부르지 않는다. 그래서 흐름 1·2의 `checkHost`가 IP 표기를 따로 막는다. <!-- secret-scan:allow 예시 주소 -->

값 예시: `mixed.test` → DNS 응답 `[93.184.216.34, 10.0.0.5]` <!-- secret-scan:allow 예시 주소 -->

| 순서 | 파일(클래스.메서드) | 일어나는 일 | 다음으로 넘기는 것 |
|---|---|---|---|
| 1 | `SafeDns.lookup` 1번 | 이름 자체 검사(`checkHost`): `localhost` 같은 이름은 DNS를 묻기 전에 `SsrfBlockedException` | 통과 |
| 2 | `SafeDns.lookup` 2번 → `resolve` | 운영체제 DNS(`InetAddress.getAllByName`). 실패·빈 응답은 `UnknownHostException` → 흐름 2에서 `NETWORK_ERROR`(재시도, D6) | `[93.184.216.34, 10.0.0.5]` | <!-- secret-scan:allow 예시 주소 -->
| 3 | `SafeDns.lookup` 3번 | **모든 주소**를 분류기로 본다. `10.0.0.5`가 사설 → `SsrfBlockedException`. 하나라도 막히면 전체 거부(SSRF-04) | 예외 → OkHttp → 흐름 2의 4-1번 → `SSRF_BLOCKED` | <!-- secret-scan:allow 예시 주소 -->
| 4 | `SafeDns.lookup` 4번 (전부 통과했을 때) | **첫 주소 하나만** 돌려준다 | `[93.184.216.34]` → OkHttp가 이 주소로만 연결 | <!-- secret-scan:allow 예시 주소 -->

- 4번에서 하나만 주는 이유: OkHttp 5.5.1은 `retryOnConnectionFailure(false)`여도 DNS가 준 다음 주소로 다시 붙어 본다(Task 049 테스트로 확인). 주소를 하나만 주면 막히거나 연결이 거부됐을 때 그대로 끝난다(D5).
- DNS 리바인딩(첫 조회는 공인, 다음 조회는 127.0.0.1): OkHttp는 받은 주소로 바로 연결하고 같은 연결 안에서 다시 묻지 않는다. 리다이렉트로 다시 물으면 그때 다시 이 흐름을 지나 막힌다(Task 052 보고서 "DNS 리바인딩" 줄).
- 테스트는 `resolve` 하나만 바꾼 `FakeDns`를 쓴다. 1·3·4번 검사는 운영 그대로다(D7 조건 2).

---

## 흐름 4. 연결 직전 검사: `SafeSocketFactory`

**누가 무엇을 하나**: OkHttp가 실제 TCP 연결을 여는 마지막 순간에, 목적지 IP와 포트를 한 번 더 본다. 앞 겹을 어떤 경로로든 건너뛴 주소가 와도 문 앞에서 막힌다. HTTPS도 OkHttp가 이 팩토리로 평문 소켓을 먼저 연 뒤 TLS를 얹으므로 같은 문을 지난다.

값 예시: `93.184.216.34:443` (흐름 3이 돌려준 주소, https) <!-- secret-scan:allow 예시 주소 -->

| 순서 | 파일(클래스.메서드) | 일어나는 일 | 다음으로 넘기는 것 |
|---|---|---|---|
| 1 | `SafeSocketFactory.createSocket()` | OkHttp가 빈 소켓을 만든다. 우리 `GuardedSocket`이 돌아간다. 이름으로 여는 `createSocket(String, int)`는 거부(운영체제가 검사 없이 DNS를 다시 묻기 때문) | `GuardedSocket` |
| 2 | `GuardedSocket.connect(주소, 시간)` | 두 가지 connect 모두 여기로 모인다(SSRF-06) | `checkAndResolveTarget(93.184.216.34:443)` | <!-- secret-scan:allow 예시 주소 -->
| 3 | `SafeSocketFactory.checkAndResolveTarget` 1~4번 | IP·포트 형식인지 → IP로 바뀐 주소인지 → 포트 80/443인지 → 분류기. 하나라도 걸리면 `SsrfBlockedException`, 소켓은 열리지 않는다 | 통과 |
| 4 | `checkAndResolveTarget` 5번 → `connectTarget` | 운영에서는 그대로. 테스트에서만 80·443을 테스트 서버 포트로 돌린다(D7 조건 1, 검사가 끝난 뒤) | `93.184.216.34:443` | <!-- secret-scan:allow 예시 주소 -->
| 5 | `Socket.connect` (JDK) | 실제 연결. 직전에 `ConnectionLogListener.connectStart`가 `외부 연결 시작 host=blog.example address=93.184.216.34 port=443`을 남긴다(SSRF-11) [외부] | TLS → 흐름 2로 응답 | <!-- secret-scan:allow 예시 주소 -->

- HTTPS 인증서 검사: 연결은 IP로 했지만 OkHttp는 원래 이름(`blog.example`)으로 SNI를 보내고 인증서를 확인한다(SSRF-05). 이름이 다른 인증서면 `SSLPeerUnverifiedException` → `NETWORK_ERROR`(Task 048 테스트).

이 흐름을 받쳐 주는 클라이언트 설정(`SafeHttpClientConfig.baseBuilder`, 운영 빈 `safeOkHttpClient`):

| 설정 | 막는 것 |
|---|---|
| `proxy(NO_PROXY)` | JVM·환경 프록시를 타면 4번이 프록시 주소만 보게 된다 |
| `protocols(HTTP_1_1)`, `ConnectionPool(0, …)`, `Connection: close` | 앞 요청의 연결을 다시 써서 흐름 3·4를 건너뛰는 것 |
| `followRedirects(false)` | OkHttp가 검사 없이 리다이렉트를 따라가는 것(흐름 5가 직접 한다) |
| `retryOnConnectionFailure(false)`, `fastFallback(false)` | 막힌 뒤 다른 경로로 다시 붙는 것, 여러 주소 동시 연결(D5) |

---

## 흐름 5. 리다이렉트를 직접 따라가기

흐름 2의 반복 부분을 리다이렉트 관점에서 다시 본다. 핵심은 **다음 주소를 실제 요청과 똑같은 규칙(OkHttp `HttpUrl`)으로 풀고, 그 결과에 검사를 한다**는 것이다. 글자 그대로 검사하면 해석기 차이로 뚫린다.

| Location 값 | `HttpUrl.resolve` 결과 호스트 | 결과 |
|---|---|---|
| `/next` | 같은 호스트 `blog.example` | 다시 흐름 2의 3번부터(DNS 다시 조회) |
| `//127.0.0.1/` | `127.0.0.1` | `SSRF_BLOCKED` |
| `\\127.0.0.1/`, `/\127.0.0.1/` | `127.0.0.1`(역슬래시를 슬래시로 읽음) | `SSRF_BLOCKED` |
| `http://127。0。0。1/` (전각 점) | `127.0.0.1`(OkHttp가 점으로 바꿈) | `SSRF_BLOCKED` |
| `http://[::1]/` | `::1`(대괄호 없음) | `checkHost` 2단계에서 IPv6로 → `SSRF_BLOCKED` |
| `http://@ok.test/`, `/\@ok.test/` | 빈 사용자 정보를 지움 | 지워지기 전에 `hasUserInfoMark`가 잡아 `INVALID_URL` |
| Location 없음 / 4번째 리다이렉트 | — | `INVALID_URL` |

- 15초 공유 마감: 단계마다 새로 15초를 주지 않고, 남은 시간만 준다(`execute` 1·2번). 느린 리다이렉트 3번이 각자 5초씩 쓰면 마지막 단계 도중 끊긴다(Task 050 테스트: 마감 1초, 0.4초 지연 4단계 → 1.5초 안에 `NETWORK_ERROR`).

---

## 흐름 6. 응답 읽기: 형식·크기·시간 (`SafeHttpClient.readBody`)

**누가 무엇을 하나**: 200 응답이 와도 바로 다 읽지 않는다. HTML인지 먼저 보고, 압축을 푼 뒤의 바이트를 세며 5MB를 넘는 순간 끊는다. 상자에 "책"이라고 적혀 있는지 보고, 들어오는 양을 저울에 올려 두다가 정해진 무게를 넘으면 그만 받는 것과 같다.

값 예시: `Content-Type: text/html`, `Content-Encoding: gzip`, 압축 50KB → 풀면 50MB(압축 폭탄)

| 순서 | 파일(클래스.메서드) | 일어나는 일 | 다음으로 넘기는 것 |
|---|---|---|---|
| 1 | `readBody` 1번 → `isHtml` | `text/html`, `application/xhtml+xml`만(대소문자·`charset` 무관). 헤더가 없거나 `text/html-evil`, `text/plain`이면 `UNSUPPORTED_CONTENT_TYPE` | 통과 |
| 2 | `readBody` 2번 | `Content-Length`는 보지 않는다. OkHttp가 gzip을 풀어 주는 스트림에서 8KB씩 읽으며 센다 | 누적 바이트 |
| 3 | `readBody` 3번 | 누적이 5,242,880바이트를 넘는 순간 `RESPONSE_TOO_LARGE`. 메모리에는 한도 + 한 조각까지만 쌓인다 | 예외 |
| 4 | `readBody` 4번 (한도 안일 때) | 글자로 바꾸지 않고 바이트와 헤더의 `charset`(없으면 null)을 넘긴다. 글자 변환은 다음 단계인 `PageMetadataExtractor.parse`가 문서의 meta 태그까지 보고 한다(PRD SSRF-10, EUC-KR 깨짐 방지) | `FetchResult.body`, `FetchResult.charset` |

- 읽는 시간도 흐름 2의 같은 마감에 들어간다. 첫 바이트가 20초 늦거나 1초에 1바이트씩 오면 마감에 끊겨 `NETWORK_ERROR`(재시도).
- 이 HTML을 jsoup로 해석하는 것은 `ExtractJobHandler.handle`의 3번이다. 받아 둔 바이트만 해석하고(`Jsoup.parse(InputStream, charsetName, baseUri)`), jsoup가 직접 접속하게 하지 않는다(SSRF-10).

---

## 흐름 사이의 공통점과 차이

- **판정은 하나, 묻는 곳은 넷**: 분류기 `isBlocked` 하나를 흐름 1(저장 글자), 흐름 2·5(요청 글자), 흐름 3(DNS 응답), 흐름 4(실제 연결)가 함께 쓴다. 대역을 고치면 네 곳이 같이 바뀐다.
- **왜 겹이 여러 개인가**: IP 표기는 DNS를 지나지 않아(흐름 3이 못 봄) 흐름 1·2가 막고, 도메인은 글자로는 알 수 없어(흐름 1이 못 봄) 흐름 3이 막는다. 흐름 4는 앞 겹이 놓친 무엇이든 마지막에 막는 안전망이다.
- **실패 유형의 차이**: 막힌 것(`SSRF_BLOCKED`)과 형식 위반(`INVALID_URL`), 크기·형식(`RESPONSE_TOO_LARGE`, `UNSUPPORTED_CONTENT_TYPE`)은 다시 해도 같아서 즉시 실패, 연결 실패·DNS 실패·시간 초과(`NETWORK_ERROR`)와 408·429·5xx는 재시도다(PRD 4.6). 유형별 횟수는 `JobRetryPolicy.maxAttempts`가 정한다(즉시 실패 1회, 재시도 4회. `code-flow-stage2.md` 흐름 7).
- **저장 때와 수집 때가 다른 점**: 저장 때는 막히면 모두 400 `INVALID_URL`(이유를 숨김), 수집 때는 이유별 유형으로 작업에 기록한다.
