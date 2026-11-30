package com.init.kwave.common.util;

// LIKE 검색에서 사용자가 입력한 글자를 와일드카드가 아닌 일반 글자로 다루기 위한 도구.
// MySQL · H2 모두 LIKE 의 기본 이스케이프 문자가 \ 라서 ESCAPE 구문 없이 동작한다.
public final class LikePatterns {

    private LikePatterns() {
    }

    // 검색어의 \ % _ 앞에 \ 를 붙여 LIKE 에서 글자 그대로 비교되게 한다
    public static String escape(String keyword) {
        if (keyword == null) {
            return null;
        }
        return keyword
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
