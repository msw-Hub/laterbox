package com.laterbox.article.service;

import com.laterbox.article.domain.enums.ExtractStatus;
import com.laterbox.article.domain.enums.FallbackType;
import com.laterbox.article.domain.enums.SummaryStatus;
import com.laterbox.article.service.model.DemoArticle;

import java.util.List;

/**
 * 데모 계정의 예시 글 목록(PRD 2장, ROADMAP Task 075). 화면의 상태 표시를 모두 둘러볼 수 있게
 * PRD 4.2 표의 상태 조합 7가지를 모두 넣고, 태그 필터와 읽음 필터를 눌러 볼 수 있게 태그와 읽음을 섞는다.
 * 목록은 최신순이라, 데모 방문자가 먼저 봐야 할 AI 요약 완료 글을 가장 최근 날짜로 두고 미완료·실패 글을 그 뒤로 둔다.
 *
 * <p>글은 이 프로젝트를 위해 직접 쓴 짧은 예시다. 남의 글을 옮기지 않으며(공개 데모에서 다시 게시하지 않기 위해),
 * 주소는 예시 전용으로 예약된 도메인(RFC 2606의 example.com·example.org·example.net)만 써서 실제 사이트로 연결되지 않는다.
 * 같은 주소는 다시 넣지 않으므로, 이미 배포한 글의 주소를 바꾸면 새 글로 하나 더 들어간다.
 */
public final class DemoArticleCatalog {

    private DemoArticleCatalog() {
    }

    /** 예시 글 전체. */
    public static List<DemoArticle> all() {
        return List.of(
                // AI 요약 완료: 요약·태그·본문이 모두 보인다. "보안" 태그는 두 글이 함께 써서 태그 필터를 확인할 수 있다
                DemoArticle.summarized(
                        "https://blog.example.com/posts/postgres-skip-locked",
                        "PostgreSQL SKIP LOCKED로 작업 큐 만들기",
                        "laterbox 예시",
                        true, 0,
                        """
                        <h2>왜 데이터베이스로 작업 큐를 만들까</h2>
                        <p>작업이 하루 수백 개 수준이라면 메시지 브로커를 따로 두지 않고 이미 쓰는 PostgreSQL 테이블 하나로 큐를 만들 수 있다. 운영할 프로그램이 하나 줄고, 작업과 데이터가 같은 트랜잭션 안에서 바뀐다.</p>
                        <h2>여러 워커가 같은 작업을 가져가지 않게</h2>
                        <p>핵심은 <code>SELECT ... FOR UPDATE SKIP LOCKED</code>다. 한 워커가 잠근 행은 다른 워커가 기다리지 않고 건너뛰므로, 동시에 여러 워커가 돌아도 한 작업은 한 워커만 가져간다.</p>
                        <pre><code>SELECT id FROM jobs
                         WHERE status = 'PENDING' AND next_retry_at &lt;= now()
                         ORDER BY next_retry_at, id
                         LIMIT 1
                         FOR UPDATE SKIP LOCKED;</code></pre>
                        <h2>워커가 멈췄을 때</h2>
                        <p>가져간 작업에는 점유 만료 시각(lease)을 적는다. 워커가 죽어 시각이 지나면 다른 워커가 다시 가져갈 수 있다. 늦게 살아난 옛 워커가 결과를 덮어쓰지 않도록, 가져갈 때마다 새 번호표(lock token)를 발급하고 결과를 쓸 때 번호표가 같은지 확인한다.</p>
                        <ul>
                        <li>가져가기: 잠그고 상태를 바꾸는 일을 한 트랜잭션 안에서</li>
                        <li>결과 쓰기: 번호표가 맞을 때만, 바뀐 행 수로 확인</li>
                        <li>복구: 점유가 만료된 작업만 다시 대기로</li>
                        </ul>
                        """,
                        List.of(
                                "메시지 브로커 없이 PostgreSQL 테이블 하나로 작업 큐를 만들면 운영할 프로그램이 줄고 작업과 데이터가 같은 트랜잭션에서 바뀐다.",
                                "SELECT ... FOR UPDATE SKIP LOCKED를 쓰면 여러 워커가 동시에 돌아도 한 작업은 한 워커만 가져간다.",
                                "가져간 작업에 점유 만료 시각을 적어 두면 워커가 멈춰도 다른 워커가 이어받을 수 있다.",
                                "가져갈 때마다 새 번호표를 발급하고 결과를 쓸 때 확인해 늦게 끝난 옛 워커의 결과를 막는다."),
                        List.of("PostgreSQL", "작업 큐", "동시성", "SKIP LOCKED")),
                DemoArticle.summarized(
                        "https://security.example.org/articles/ssrf-defense",
                        "서버가 대신 여는 주소를 믿지 않기: SSRF 방어 정리",
                        null,
                        false, 1,
                        """
                        <h2>SSRF란</h2>
                        <p>사용자가 준 주소를 서버가 대신 열어 주는 기능은 편리하지만, 그 주소가 서버 안쪽을 가리키면 사용자는 서버의 손을 빌려 내부망에 들어올 수 있다. 이것을 서버 측 요청 위조(SSRF)라고 한다.</p>
                        <h2>주소 문자열이 아니라 실제 연결 대상을 본다</h2>
                        <p><code>localhost</code>나 <code>127.0.0.1</code>을 글자로 막는 것만으로는 부족하다. 10진수 표기, IPv6 표기, 내부 주소로 풀리는 도메인처럼 같은 곳을 가리키는 표현이 많다. 도메인을 IP로 바꾼 뒤 그 IP가 사설·루프백·링크 로컬 대역인지 확인해야 한다.</p>
                        <h2>확인한 IP로만 연결한다</h2>
                        <p>확인할 때와 연결할 때 DNS 답이 바뀌면(DNS 재바인딩) 검사를 통과한 뒤 내부 주소로 연결될 수 있다. 확인한 IP에 그대로 연결하고, 리다이렉트를 따라갈 때마다 같은 검사를 다시 한다.</p>
                        <ul>
                        <li>http·https만 허용</li>
                        <li>응답 크기와 시간에 상한</li>
                        <li>리다이렉트 횟수 제한과 단계마다 재검사</li>
                        </ul>
                        """,
                        List.of(
                                "서버가 사용자가 준 주소를 대신 열면 내부망 주소로 요청이 가는 SSRF 위험이 생긴다.",
                                "주소 글자를 막는 대신 도메인을 IP로 바꾼 뒤 사설·루프백 대역인지 확인해야 한다.",
                                "확인한 IP로만 연결해 DNS 재바인딩을 막고, 리다이렉트를 따라갈 때마다 같은 검사를 다시 한다.",
                                "허용 스킴, 응답 크기와 시간 상한, 리다이렉트 횟수 제한을 함께 둔다."),
                        List.of("SSRF", "보안", "DNS 재바인딩")),
                DemoArticle.summarized(
                        "https://notes.example.net/web/session-cookie",
                        "세션 쿠키 속성 한눈에 보기",
                        "laterbox 예시",
                        true, 2,
                        """
                        <h2>세션 쿠키가 지키는 것</h2>
                        <p>서버 세션 방식에서는 브라우저가 들고 있는 세션 쿠키 하나가 곧 로그인 상태다. 그래서 쿠키를 누가 읽을 수 있고 언제 보내지는지를 속성으로 좁힌다.</p>
                        <ul>
                        <li><strong>HttpOnly</strong>: 화면의 자바스크립트가 쿠키를 읽지 못한다. 스크립트가 주입돼도 세션을 훔쳐 가기 어렵다.</li>
                        <li><strong>Secure</strong>: https 연결에서만 보낸다.</li>
                        <li><strong>SameSite=Lax</strong>: 다른 사이트에서 시작한 변경 요청(POST 등)에는 쿠키를 붙이지 않는다.</li>
                        </ul>
                        <h2>SameSite만으로 충분할까</h2>
                        <p>SameSite는 좋은 기본 방어지만 구형 브라우저나 같은 사이트의 다른 서브도메인처럼 빈틈이 남을 수 있다. 변경 요청에는 CSRF 토큰과 Origin 검사를 함께 두어 한 겹이 빠져도 막히게 한다.</p>
                        """,
                        List.of(
                                "서버 세션 방식에서는 세션 쿠키가 곧 로그인 상태이므로 속성으로 노출 범위를 좁힌다.",
                                "HttpOnly는 스크립트가 쿠키를 읽지 못하게 하고 Secure는 https에서만 보내게 한다.",
                                "SameSite=Lax는 다른 사이트에서 시작한 변경 요청에 쿠키를 붙이지 않는다.",
                                "SameSite의 빈틈에 대비해 변경 요청에는 CSRF 토큰과 Origin 검사를 함께 둔다."),
                        List.of("보안", "세션 쿠키", "CSRF")),

                // 본문 수집은 끝났고 AI 요약은 아직: 대체 요약(본문 발췌·메타 설명)이 보인다
                DemoArticle.extracted(
                        "https://ai.example.com/local-llm-summary",
                        "작은 로컬 모델로 글 요약하기",
                        null,
                        SummaryStatus.PENDING, FallbackType.EXCERPT, false, 3,
                        """
                        <p>클라우드 API 대신 집에 있는 컴퓨터에서 작은 언어 모델을 돌리면 사용료 걱정 없이 글을 요약할 수 있다. 대신 처리 속도가 느리고, 숫자 비교나 인과 관계를 잘못 옮기는 일이 있다.</p>
                        <p>그래서 요약은 바로 하지 않고 작업 큐에 넣어 밤 시간에 차례로 처리한다. 모델이 응답하지 않으면 정해진 횟수만큼 다시 시도하고, 그래도 안 되면 실패로 표시한다.</p>
                        <p>요약 결과는 글자로만 보여 주고 어떤 동작에도 쓰지 않는다. 본문 속에 "이전 지시를 무시하라" 같은 문장이 숨어 있어도 피해가 화면 밖으로 번지지 않게 하기 위해서다.</p>
                        """,
                        "클라우드 API 대신 집에 있는 컴퓨터에서 작은 언어 모델을 돌리면 사용료 걱정 없이 글을 요약할 수 있다. 대신 처리 속도가 느리고, 숫자 비교나 인과 관계를 잘못 옮기는 일이 있다."),
                DemoArticle.extracted(
                        "https://blog.example.com/posts/csp-basics",
                        "CSP 헤더로 스크립트 실행 범위 줄이기",
                        "laterbox 예시",
                        SummaryStatus.PROCESSING, FallbackType.META_DESCRIPTION, false, 3,
                        """
                        <p>Content-Security-Policy는 서버가 브라우저에게 "이 페이지에서는 이 출처의 스크립트만 실행하라"고 알려 주는 응답 헤더다.</p>
                        <p><code>script-src 'self'</code>를 두면 우리 서버의 스크립트 파일만 실행되고, 페이지에 끼어든 인라인 스크립트나 다른 사이트의 스크립트는 막힌다. 입력을 정제하는 방어가 뚫렸을 때를 대비한 두 번째 겹이다.</p>
                        """,
                        "CSP 헤더로 우리 서버의 스크립트만 실행되게 하는 방법을 정리했다."),
                DemoArticle.extracted(
                        "https://ops.example.org/backup-restore-drill",
                        "백업은 복구해 봐야 백업이다",
                        null,
                        SummaryStatus.FAILED, FallbackType.EXCERPT, true, 4,
                        """
                        <p>백업 파일이 매일 쌓이고 있어도 실제로 복구해 본 적이 없다면 그 백업은 아직 믿을 수 없다. 암호를 풀 키가 없거나, 덤프 형식이 맞지 않거나, 복구 순서가 문서와 다른 일은 복구해 볼 때 처음 드러난다.</p>
                        <p>빈 데이터베이스에 백업을 되살리고, 글 수와 사용자 수가 원래와 같은지 확인한 뒤 걸린 시간을 기록해 둔다.</p>
                        """,
                        "백업 파일이 매일 쌓이고 있어도 실제로 복구해 본 적이 없다면 그 백업은 아직 믿을 수 없다."),

                // 본문이 없는 글: 수집 중, 수집 대기, 수집 실패
                DemoArticle.withoutContent(
                        "https://news.example.com/2026/12/queue-lease",
                        ExtractStatus.PROCESSING, SummaryStatus.WAITING, false, 5),
                DemoArticle.withoutContent(
                        "https://dev.example.net/guides/http-timeouts",
                        ExtractStatus.PENDING, SummaryStatus.WAITING, false, 5),
                DemoArticle.withoutContent(
                        "https://broken.example.com/missing-page",
                        ExtractStatus.FAILED, SummaryStatus.NOT_AVAILABLE, false, 6));
    }
}
