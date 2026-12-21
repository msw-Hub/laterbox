package com.laterbox.infra.http;

import com.laterbox.infra.http.TargetUrlPolicy.HostVerdict;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Dns;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;

/**
 * SSRF 검사를 거치는 DNS 조회(PRD 5.2 SSRF-04, Task 047). OkHttp가 도메인 주소에 연결하기 전에 부른다.
 *
 * <p>받은 주소를 모두 검사하고, 하나라도 차단 대역이면 연결 자체를 거부한다. 통과하면 첫 주소 하나만 OkHttp에 돌려주므로,
 * OkHttp는 검사한 주소로만 연결하고 같은 요청 안에서 DNS를 다시 묻지 않는다(DNS 리바인딩 방어, 시나리오 27).
 * 예: {@code ok.test → [8.8.8.8]} 통과, {@code mixed.test → [8.8.8.8, 10.0.0.5]} 거부. (secret-scan:allow 예시 주소)
 *
 * <p>조회 실패나 빈 응답은 일시적인 문제일 수 있어 {@code UnknownHostException}(재시도 대상 NETWORK_ERROR)으로 둔다(결정 D6).
 *
 * <p>테스트는 {@link #resolve(String)} 하나만 바꿔 가짜 DNS 응답을 넣는다(결정 D7 조건 2). 검사 순서는 바꾸지 않는다.
 */
@Slf4j
@Component
public class SafeDns implements Dns {

    private final AddressClassifier classifier;

    public SafeDns(AddressClassifier classifier) {
        this.classifier = classifier;
    }

    /**
     * 호스트 이름을 주소 목록으로 바꾸고, 모든 주소가 허용될 때만 돌려준다.
     */
    @Override
    public List<InetAddress> lookup(String hostname) throws UnknownHostException {
        // 1. 이름 자체가 막혀야 하는 경우(localhost 등)는 DNS를 묻기 전에 거부한다(결정 D3)
        HostVerdict verdict = TargetUrlPolicy.checkHost(hostname, classifier);
        if (verdict == HostVerdict.BLOCKED || verdict == HostVerdict.MALFORMED) {
            log.warn("SSRF 차단: 허용하지 않는 호스트 이름 host={}", hostname);
            throw new SsrfBlockedException("허용하지 않는 호스트 이름");
        }

        // 2. 운영체제 DNS로 조회한다. 실패하면 UnknownHostException이 그대로 올라간다(결정 D6)
        InetAddress[] resolved = resolve(hostname);
        if (resolved == null || resolved.length == 0) {
            throw new UnknownHostException("DNS 응답이 비어 있음: " + hostname);
        }

        // 3. 받은 주소를 하나도 빠짐없이 검사한다. 하나라도 막히면 전체를 거부한다(SSRF-04)
        for (InetAddress address : resolved) {
            if (classifier.isBlocked(address)) {
                log.warn("SSRF 차단: DNS 응답에 차단 대역 주소 host={} address={}", hostname, address.getHostAddress());
                throw new SsrfBlockedException("DNS 응답에 차단 대역 주소");
            }
        }

        // 4. 검사를 통과한 주소 가운데 첫 주소 하나만 돌려준다(결정 D5)
        //    OkHttp 5.5.1은 retryOnConnectionFailure(false)여도 한 요청 안에서 DNS가 준 다음 주소로 다시 연결해 본다
        //    (Task 049 테스트로 확인). 주소를 하나만 주어야 연결 직전 검사에 막히거나 연결이 거부됐을 때 그대로 끝난다.
        return List.of(resolved[0]);
    }

    /**
     * 실제 DNS 조회. 테스트에서만 이 메서드를 바꿔 가짜 응답을 넣는다.
     */
    protected InetAddress[] resolve(String hostname) throws UnknownHostException {
        return InetAddress.getAllByName(hostname);
    }
}
