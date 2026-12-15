package com.laterbox.infra.http;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.List;

/**
 * 검사는 운영 그대로 거친 뒤, 80·443 연결만 테스트 서버 포트로 돌려주는 소켓 팩토리(결정 D7 조건 1).
 * 운영 코드에는 포트 예외 설정이 없다. 검사를 통과한 연결 주소를 기록한다.
 */
class TestSocketFactory extends SafeSocketFactory {

    private final int httpPort;  // 80으로 온 연결을 보낼 테스트 서버 포트
    private final int httpsPort; // 443으로 온 연결을 보낼 테스트 서버 포트
    final List<InetSocketAddress> connected = new ArrayList<>(); // 검사를 통과한 연결(원래 포트 그대로)
    final List<SocketAddress> attempts = new ArrayList<>();       // 검사에 들어온 모든 연결 시도(막힌 것 포함)

    TestSocketFactory(AddressClassifier classifier, int httpPort, int httpsPort) {
        super(classifier);
        this.httpPort = httpPort;
        this.httpsPort = httpsPort;
    }

    @Override
    SocketAddress checkAndResolveTarget(SocketAddress endpoint) throws IOException {
        synchronized (this) {
            attempts.add(endpoint);
        }
        return super.checkAndResolveTarget(endpoint);
    }

    @Override
    protected synchronized SocketAddress connectTarget(InetSocketAddress checked) {
        connected.add(checked);
        int port = httpPort;
        if (checked.getPort() == 443) {
            port = httpsPort;
        }
        return new InetSocketAddress(checked.getAddress(), port);
    }
}
