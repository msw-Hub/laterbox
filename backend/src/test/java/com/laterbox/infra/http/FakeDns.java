package com.laterbox.infra.http;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 조회 함수 하나만 바꾼 SafeDns(결정 D7 조건 2). 이름마다 정해 둔 응답을 돌려주고, 물어본 이름을 기록한다. 검사 순서는 운영 그대로다.
 */
class FakeDns extends SafeDns {

    private final Map<String, List<InetAddress[]>> answers = new HashMap<>(); // 이름마다 차례로 돌려줄 응답
    final List<String> asked = new ArrayList<>(); // 물어본 이름(순서대로)

    FakeDns(AddressClassifier classifier) {
        super(classifier);
    }

    /** 이 이름을 물으면 이 IP들을 돌려준다. IP가 없으면 빈 응답이다. */
    FakeDns answer(String host, String... ips) {
        List<InetAddress[]> sequence = new ArrayList<>();
        sequence.add(toAddresses(ips));
        answers.put(host, sequence);
        return this;
    }

    /** 첫 조회에는 first, 그다음 조회부터는 then을 돌려준다(DNS 리바인딩 흉내). */
    FakeDns answerThen(String host, String first, String then) {
        List<InetAddress[]> sequence = new ArrayList<>();
        sequence.add(toAddresses(first));
        sequence.add(toAddresses(then));
        answers.put(host, sequence);
        return this;
    }

    private static InetAddress[] toAddresses(String... ips) {
        InetAddress[] addresses = new InetAddress[ips.length];
        for (int i = 0; i < ips.length; i++) {
            try {
                addresses[i] = InetAddress.getByName(ips[i]);
            } catch (UnknownHostException e) {
                throw new IllegalArgumentException(e);
            }
        }
        return addresses;
    }

    @Override
    protected synchronized InetAddress[] resolve(String hostname) throws UnknownHostException {
        asked.add(hostname);
        List<InetAddress[]> sequence = answers.get(hostname);
        if (sequence == null) {
            throw new UnknownHostException("가짜 DNS에 없는 이름: " + hostname);
        }
        // 응답이 여러 개면 앞에서부터 하나씩 쓰고, 마지막 응답은 계속 돌려준다
        if (sequence.size() > 1) {
            return sequence.remove(0);
        }
        return sequence.get(0);
    }
}
