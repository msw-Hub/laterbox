package com.laterbox.infra.ollama;

import java.util.regex.Pattern;

/**
 * 눈에 보이지 않지만 모델은 읽는 문자를 지운다(PRD 5.4). 숨긴 지시를 넣거나 화면의 글자 순서를 뒤집는 데 쓰인다.
 */
final class InvisibleChars {

    // 짝 없는 서로게이트. 먼저 지워야 다른 문자를 지운 뒤 남은 조각끼리 합쳐지지 않는다
    private static final Pattern LONE_SURROGATE = Pattern.compile("\\p{Cs}");

    // 제어 문자(줄바꿈·탭 제외), 서식 문자(폭 없는 공백, 방향 제어 등), 태그 문자, 보충 이체자 선택자,
    // 빈칸으로 보이는 한글 채움 문자.
    // U+200D는 이모지 여러 개를 하나로 잇는 문자라 남긴다
    private static final Pattern INVISIBLE =
            Pattern.compile("[[\\p{Cc}&&[^\\t\\n\\r]][\\p{Cf}&&[^\\x{200D}]][\\x{E0000}-\\x{E007F}][\\x{E0100}-\\x{E01EF}][\\x{115F}\\x{1160}\\x{3164}\\x{FFA0}]]");

    static String remove(String value) {
        return INVISIBLE.matcher(LONE_SURROGATE.matcher(value).replaceAll("")).replaceAll("");
    }

    private InvisibleChars() {
    }
}
