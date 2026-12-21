package com.laterbox.infra.http;

import com.laterbox.infra.http.TargetUrlPolicy.HostVerdict;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import okio.BufferedSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.Charset;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * 외부 웹 페이지를 안전하게 가져오는 유일한 입구(PRD 5.2, Task 050). 외부 URL 요청은 모두 이 클래스를 거친다.
 *
 * <p>리다이렉트는 OkHttp에 맡기지 않고 직접 따라가며, 단계마다 주소 검사(스킴·포트·userinfo·IP 표기·localhost)를 다시 한다
 * (SSRF-03·08). 도메인이 가리키는 주소는 {@link SafeDns}, 실제 연결 주소는 {@link SafeSocketFactory}가 단계마다 검사한다.
 * 리다이렉트를 포함한 전체 시간은 마감 하나를 나눠 쓴다(15초).
 *
 * <p>실패는 모두 {@link FetchException}(PRD 4.6 오류 유형)으로 바꿔 내보낸다. 차단 예외({@link SsrfBlockedException})는
 * {@code IOException}의 하위 클래스라서 반드시 먼저 잡아 {@code SSRF_BLOCKED}로 바꾼다(검수 결정 N7).
 * 예: {@code http://ok.test/} → 302 {@code http://127.0.0.1/} → {@code SSRF_BLOCKED}.
 */
@Slf4j
@Component
@EnableConfigurationProperties(FetchProperties.class)
public class SafeHttpClient {

    private final OkHttpClient client;
    private final AddressClassifier classifier;
    private final FetchProperties properties;

    private static final Pattern SCHEME = Pattern.compile("[a-zA-Z][a-zA-Z0-9+.-]*"); // 주소 앞 스킴 이름
    private static final long READ_CHUNK_BYTES = 8192; // 본문을 한 번에 읽는 최대 바이트

    public SafeHttpClient(OkHttpClient safeOkHttpClient, AddressClassifier classifier, FetchProperties properties) {
        this.client = safeOkHttpClient;
        this.classifier = classifier;
        this.properties = properties;
    }

    /**
     * 주소의 HTML을 가져온다. 리다이렉트는 최대 횟수까지 따라간다.
     */
    public FetchResult fetch(String url) throws FetchException {
        // 1. 처음 주소를 실제 요청에 쓰는 형태(HttpUrl)로 푼다. 빈 사용자 정보는 풀기 전에 막는다
        if (hasUserInfoMark(url)) {
            throw new FetchException(FetchError.INVALID_URL, "주소에 사용자 정보 표시");
        }
        HttpUrl current = HttpUrl.parse(url);
        if (current == null) {
            throw new FetchException(FetchError.INVALID_URL, "주소 형식 오류");
        }
        // 2. 리다이렉트를 포함한 전체 마감 시각을 정한다
        long deadline = System.nanoTime() + properties.totalTimeout().toNanos();

        for (int redirects = 0; ; redirects++) {
            // 3. 이번 단계 주소를 검사한다(처음 주소와 리다이렉트 주소 모두)
            checkTarget(current);

            // 4. 남은 시간만큼만 기다리며 요청한다
            Response response = execute(current, deadline);
            try {
                // 5. 리다이렉트면 다음 주소를 정하고 다시 검사하러 간다
                if (isRedirect(response.code())) {
                    if (redirects >= properties.maxRedirects()) {
                        throw new FetchException(FetchError.INVALID_URL, "리다이렉트 최대 횟수 초과");
                    }
                    current = nextUrl(response);
                    continue;
                }
                // 6. 성공이 아니면 상태 코드로 실패 유형을 정한다
                if (!response.isSuccessful()) {
                    throw statusFailure(response);
                }
                // 7. 형식과 크기 제한을 지키며 본문을 읽는다(Task 051)
                return readBody(current.toString(), response);
            } finally {
                response.close();
            }
        }
    }

    // 스킴·포트 짝, userinfo, 호스트(IP 표기·localhost)를 검사한다. 도메인은 연결할 때 SafeDns가 검사한다
    private void checkTarget(HttpUrl url) throws FetchException {
        // 1. http는 80, https는 443만(결정 D4). HttpUrl.port()는 적지 않은 포트를 기본 포트로 돌려준다
        if (!TargetUrlPolicy.isAllowedSchemeAndPort(url.scheme(), url.port())) {
            throw new FetchException(FetchError.INVALID_URL, "허용하지 않는 스킴·포트");
        }
        // 2. 아이디·비밀번호가 들어 있는 주소는 받지 않는다
        if (!url.username().isEmpty() || !url.password().isEmpty()) {
            throw new FetchException(FetchError.INVALID_URL, "주소에 사용자 정보 포함");
        }
        // 3. IP 표기와 localhost는 여기서 판정한다. OkHttp는 IP 호스트에 DNS 검사를 거치지 않는다(SSRF-03)
        HostVerdict verdict = TargetUrlPolicy.checkHost(url.host(), classifier);
        if (verdict == HostVerdict.BLOCKED) {
            log.warn("SSRF 차단: 요청 주소의 호스트 host={}", url.host());
            throw new FetchException(FetchError.SSRF_BLOCKED, "허용하지 않는 호스트");
        }
        if (verdict == HostVerdict.MALFORMED) {
            log.warn("SSRF 차단: 표준이 아닌 호스트 표기 host={}", url.host());
            throw new FetchException(FetchError.SSRF_BLOCKED, "표준이 아닌 호스트 표기");
        }
    }

    // 남은 시간을 이번 요청의 제한 시간으로 걸고 보낸다. 네트워크 예외를 실패 유형으로 바꾼다
    private Response execute(HttpUrl url, long deadline) throws FetchException {
        // 1. 마감이 이미 지났으면 보내지 않는다
        long remaining = deadline - System.nanoTime();
        if (remaining <= 0) {
            throw new FetchException(FetchError.NETWORK_ERROR, "전체 마감 시간 초과");
        }
        // 2. 이번 호출에 남은 시간만 준다. 본문을 다 읽을 때까지가 이 시간에 들어간다
        Request request = new Request.Builder().url(url).get().build();
        Call call = client.newCall(request);
        call.timeout().timeout(remaining, TimeUnit.NANOSECONDS);
        // 3. 차단 예외를 먼저 잡는다. IOException의 하위 클래스라 순서가 바뀌면 재시도 대상으로 잘못 분류된다(N7)
        try {
            return call.execute();
        } catch (SsrfBlockedException e) {
            throw new FetchException(FetchError.SSRF_BLOCKED, e.getMessage(), null, e);
        } catch (IOException e) {
            throw new FetchException(FetchError.NETWORK_ERROR, "연결 실패: " + e.getClass().getSimpleName(), null, e);
        }
    }

    // 301·302·303·307·308만 리다이렉트로 따라간다
    private static boolean isRedirect(int code) {
        return code == 301 || code == 302 || code == 303 || code == 307 || code == 308;
    }

    // Location을 현재 주소 기준으로 풀어 다음 주소를 만든다
    private static HttpUrl nextUrl(Response response) throws FetchException {
        // 1. Location이 없으면 따라갈 곳이 없다
        String location = response.header("Location");
        if (location == null || location.isBlank()) {
            throw new FetchException(FetchError.INVALID_URL, "리다이렉트에 Location 없음");
        }
        // 2. 빈 사용자 정보(http://@host/)도 막는다. HttpUrl은 빈 사용자 정보를 지워 버려 뒤에서 알 수 없다
        if (hasUserInfoMark(location)) {
            throw new FetchException(FetchError.INVALID_URL, "리다이렉트 주소에 사용자 정보 표시");
        }
        // 3. 상대 경로와 //host 형태도 실제 요청과 같은 규칙(HttpUrl)으로 푼다
        HttpUrl next = response.request().url().resolve(location);
        if (next == null) {
            throw new FetchException(FetchError.INVALID_URL, "리다이렉트 주소 형식 오류");
        }
        return next;
    }

    // 주소의 호스트 부분에 @(사용자 정보 표시)가 있는지 본다. 빈 사용자 정보는 HttpUrl이 지워 버려 뒤에서 알 수 없다
    // 예: "http://@ok.test/", "/\\@ok.test/", "http:///@ok.test/" → true, "/login?next=https://a@b.test" → false
    static boolean hasUserInfoMark(String location) {
        // 1. 앞 공백을 건너뛰고, 스킴(http:)이 있으면 그 뒤부터 본다
        String text = location.strip();
        int position = 0;
        int colon = text.indexOf(':');
        if (colon > 0 && SCHEME.matcher(text.substring(0, colon)).matches()) {
            position = colon + 1;
        }
        // 2. 바로 뒤에 / 또는 \가 두 개 이상 이어질 때만 호스트 부분이 시작된다. 이어진 구분자는 모두 건너뛴다
        int slashes = 0;
        while (position < text.length() && (text.charAt(position) == '/' || text.charAt(position) == '\\')) {
            slashes++;
            position++;
        }
        if (slashes < 2) {
            return false;
        }
        // 3. 호스트 부분이 끝나기 전(/ \ ? #)에 @가 있으면 사용자 정보다
        for (int i = position; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '/' || c == '\\' || c == '?' || c == '#') {
                return false;
            }
            if (c == '@') {
                return true;
            }
        }
        return false;
    }

    // 성공이 아닌 상태 코드를 실패 유형으로 바꾼다(PRD 4.6)
    private static FetchException statusFailure(Response response) {
        int code = response.code();
        if (code == 408) {
            return new FetchException(FetchError.HTTP_408, "응답 상태 408");
        }
        if (code == 429) {
            return new FetchException(FetchError.HTTP_429, "응답 상태 429", response.header("Retry-After"), null);
        }
        if (code >= 500) {
            return new FetchException(FetchError.HTTP_5XX, "응답 상태 " + code);
        }
        // 4xx와, 리다이렉트가 아닌 3xx·1xx처럼 처리할 수 없는 상태는 즉시 실패로 본다
        return new FetchException(FetchError.HTTP_4XX, "응답 상태 " + code);
    }

    // HTML 응답만 받고, 압축을 푼 본문을 한도까지만 읽는다(SSRF-09). 읽는 시간도 같은 마감에 들어간다
    private FetchResult readBody(String finalUrl, Response response) throws FetchException {
        // 1. 형식은 text/html, application/xhtml+xml만 받는다. 형식 헤더가 없으면 받지 않는다
        ResponseBody body = response.body();
        MediaType type = body.contentType();
        if (!isHtml(type)) {
            throw new FetchException(FetchError.UNSUPPORTED_CONTENT_TYPE, "HTML이 아닌 응답 형식");
        }
        // 2. Content-Length는 믿지 않고, 실제로 읽은 바이트를 센다. OkHttp가 gzip을 풀어 주므로 푼 뒤의 바이트다
        long limit = properties.maxBodyBytes();
        Buffer buffer = new Buffer();
        long total = 0;
        try {
            BufferedSource source = body.source();
            while (true) {
                long read = source.read(buffer, READ_CHUNK_BYTES);
                if (read == -1) {
                    break;
                }
                total += read;
                // 3. 한도를 넘는 순간 더 읽지 않고 끊는다. 메모리에는 한도+한 조각까지만 쌓인다
                if (total > limit) {
                    throw new FetchException(FetchError.RESPONSE_TOO_LARGE, "본문이 " + limit + "바이트 초과");
                }
            }
        } catch (IOException e) {
            throw new FetchException(FetchError.NETWORK_ERROR, "본문 읽기 실패: " + e.getClass().getSimpleName(), null, e);
        }
        // 4. 글자로 바꾸지 않고 바이트와 헤더의 문자 집합을 넘긴다. 문자 집합이 없으면 추출 단계가 문서의 meta 태그로 정한다
        //    (예전에는 여기서 헤더가 없으면 UTF-8로 바꿔 EUC-KR 페이지가 깨졌다)
        // Charset charset = type.charset(StandardCharsets.UTF_8);
        // return buffer.readString(charset);
        Charset charset = type.charset();
        return new FetchResult(finalUrl, buffer.readByteArray(), charset);
    }

    // 허용하는 HTML 형식인지 본다. MediaType은 형식 이름을 소문자로 바꿔 둔다
    private static boolean isHtml(MediaType type) {
        if (type == null) {
            return false;
        }
        String name = type.type() + "/" + type.subtype();
        return name.equals("text/html") || name.equals("application/xhtml+xml");
    }
}
