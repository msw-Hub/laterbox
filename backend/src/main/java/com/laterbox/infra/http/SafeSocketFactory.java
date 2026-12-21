package com.laterbox.infra.http;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.net.SocketFactory;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketAddress;

/**
 * 연결 직전 검사(PRD 5.2 SSRF-06, Task 048). OkHttp가 TCP 연결을 여는 마지막 순간에 목적지 IP와 포트를 다시 검사한다.
 *
 * <p>앞 겹(IP 직접 표기 검사, SafeDns)을 어떤 경로로든 건너뛴 주소가 와도 여기서 막힌다. HTTPS도 OkHttp가 이 팩토리로
 * 평문 소켓을 먼저 연 뒤 그 위에 TLS를 얹으므로 같은 검사를 지난다.
 *
 * <p>막는 것: 차단 대역 IP, 아직 IP로 바뀌지 않은 주소(이름 그대로 연결하면 운영체제가 다시 DNS를 묻기 때문), 80·443이 아닌 포트.
 * 예: {@code 8.8.8.8:443} 통과, {@code 127.0.0.1:80} 거부, {@code 8.8.8.8:8080} 거부, {@code ok.test:443(미해결)} 거부.
 */
@Slf4j
@Component
public class SafeSocketFactory extends SocketFactory {

    private final AddressClassifier classifier;

    public SafeSocketFactory(AddressClassifier classifier) {
        this.classifier = classifier;
    }

    /** OkHttp가 쓰는 방식: 빈 소켓을 만든 뒤 connect를 부른다. */
    @Override
    public Socket createSocket() {
        return new GuardedSocket(this);
    }

    @Override
    public Socket createSocket(InetAddress host, int port) throws IOException {
        Socket socket = new GuardedSocket(this);
        socket.connect(new InetSocketAddress(host, port));
        return socket;
    }

    @Override
    public Socket createSocket(InetAddress host, int port, InetAddress localAddress, int localPort) throws IOException {
        Socket socket = new GuardedSocket(this);
        socket.bind(new InetSocketAddress(localAddress, localPort));
        socket.connect(new InetSocketAddress(host, port));
        return socket;
    }

    /** 이름으로 연결하면 운영체제가 검사 없이 DNS를 다시 묻으므로 받지 않는다(SSRF-06). */
    @Override
    public Socket createSocket(String host, int port) throws IOException {
        throw new SsrfBlockedException("IP로 바뀌지 않은 주소로는 연결하지 않음");
    }

    /** 이름으로 연결하면 운영체제가 검사 없이 DNS를 다시 묻으므로 받지 않는다(SSRF-06). */
    @Override
    public Socket createSocket(String host, int port, InetAddress localAddress, int localPort) throws IOException {
        throw new SsrfBlockedException("IP로 바뀌지 않은 주소로는 연결하지 않음");
    }

    /**
     * 연결해도 되는 목적지인지 검사하고, 실제로 연결할 주소를 돌려준다.
     */
    SocketAddress checkAndResolveTarget(SocketAddress endpoint) throws IOException {
        // 1. IP와 포트를 가진 주소만 받는다
        if (!(endpoint instanceof InetSocketAddress)) {
            throw new SsrfBlockedException("알 수 없는 형식의 연결 주소");
        }
        InetSocketAddress target = (InetSocketAddress) endpoint;
        // 2. 아직 IP로 바뀌지 않은 주소는 거부한다
        if (target.isUnresolved() || target.getAddress() == null) {
            log.warn("SSRF 차단: IP로 바뀌지 않은 연결 주소 host={}", target.getHostString());
            throw new SsrfBlockedException("IP로 바뀌지 않은 주소로는 연결하지 않음");
        }
        // 3. 웹 기본 포트만 허용한다(SSRF-01, 결정 D4)
        if (target.getPort() != 80 && target.getPort() != 443) {
            log.warn("SSRF 차단: 허용하지 않는 포트 port={}", target.getPort());
            throw new SsrfBlockedException("허용하지 않는 포트");
        }
        // 4. 차단 대역 IP면 거부한다
        if (classifier.isBlocked(target.getAddress())) {
            log.warn("SSRF 차단: 연결 직전 차단 대역 주소 address={}", target.getAddress().getHostAddress());
            throw new SsrfBlockedException("차단 대역 주소로는 연결하지 않음");
        }
        // 5. 검사를 통과한 주소로 연결한다
        return connectTarget(target);
    }

    /**
     * 검사를 통과한 주소 가운데 실제로 연결할 곳. 운영에서는 그대로다.
     * 테스트에서만 80·443을 테스트 서버 포트로 돌린다(결정 D7 조건 1). 검사는 이 메서드보다 먼저 끝난다.
     */
    protected SocketAddress connectTarget(InetSocketAddress checked) {
        return checked;
    }

    /**
     * connect 두 시그니처 모두에서 검사를 거치는 소켓(SSRF-06).
     */
    static class GuardedSocket extends Socket {

        private final SafeSocketFactory factory;

        GuardedSocket(SafeSocketFactory factory) {
            this.factory = factory;
        }

        @Override
        public void connect(SocketAddress endpoint) throws IOException {
            connect(endpoint, 0);
        }

        @Override
        public void connect(SocketAddress endpoint, int timeout) throws IOException {
            SocketAddress target = factory.checkAndResolveTarget(endpoint);
            super.connect(target, timeout);
        }
    }
}
