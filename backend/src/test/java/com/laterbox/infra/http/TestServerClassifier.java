package com.laterbox.infra.http;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 테스트 서버 주소만 더 허용하는 분류기(결정 D7 조건 4). 성공 흐름 테스트에서만 쓰고, 차단 테스트는 운영 분류기를 쓴다.
 * 테스트 서버는 127.0.0.2에 띄워, 차단 대상으로 쓰는 127.0.0.1과 겹치지 않게 한다.
 */
class TestServerClassifier extends AddressClassifier {

    static final String SERVER_IP = "127.0.0.2"; // 테스트 서버를 띄우는 주소

    private final List<byte[]> allowed = new ArrayList<>();

    /** 테스트 서버 주소와, 필요하면 더 허용할 주소(예: 아무도 듣지 않는 127.0.0.3)를 받는다. */
    TestServerClassifier(String... extraAllowedIps) {
        allowed.add(bytes(SERVER_IP));
        for (String ip : extraAllowedIps) {
            allowed.add(bytes(ip));
        }
    }

    @Override
    public boolean isBlocked(byte[] address) {
        for (byte[] ip : allowed) {
            if (Arrays.equals(address, ip)) {
                return false;
            }
        }
        return super.isBlocked(address);
    }

    private static byte[] bytes(String ip) {
        try {
            return InetAddress.getByName(ip).getAddress();
        } catch (UnknownHostException e) {
            throw new IllegalStateException(e);
        }
    }
}
