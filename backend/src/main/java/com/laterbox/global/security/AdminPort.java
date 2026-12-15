package com.laterbox.global.security;

import jakarta.servlet.http.HttpServletRequest;
import org.apache.catalina.connector.Connector;

/**
 * 관리 포트로 열어 둔 Tomcat 연결 문. 요청이 어느 문으로 들어왔는지 판단한다(R-09 결정: 같은 앱에 연결 문을 하나 더 연다).
 */
public class AdminPort {

    private final Connector connector;

    public AdminPort(Connector connector) {
        this.connector = connector;
    }

    /** Tomcat에 더할 연결 문. */
    Connector connector() {
        return connector;
    }

    /** 실제로 열린 관리 포트 번호. 설정이 0이면 서버가 뜬 뒤 정해진 번호다. */
    public int actualPort() {
        return connector.getLocalPort();
    }

    /** 이 요청이 관리 포트로 들어왔는지 본다. 받은 쪽 포트로 판단하므로 요청 헤더로 꾸밀 수 없다. */
    public boolean isAdminRequest(HttpServletRequest request) {
        return request.getLocalPort() == actualPort();
    }
}
