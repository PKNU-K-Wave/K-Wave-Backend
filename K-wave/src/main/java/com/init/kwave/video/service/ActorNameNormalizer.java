package com.init.kwave.video.service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

// 배우 이름을 비교용으로 정규화한다 (대소문자·띄어쓰기·하이픈·점·가운뎃점·작은따옴표 무시, 전각 → 반각)
public final class ActorNameNormalizer {

    // 공백, 하이픈(-), 점(.), 가운뎃점(· U+00B7, ・ U+30FB), 작은따옴표(')
    private static final Pattern IGNORED = Pattern.compile("[\\s\\-.\\u00B7\\u30FB']+");

    private ActorNameNormalizer() {
    }

    // 이름을 정규화해 돌려준다. null 이면 빈 문자열
    public static String normalize(String name) {
        if (name == null) {
            return "";
        }
        String folded = Normalizer.normalize(name, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        return IGNORED.matcher(folded).replaceAll("");
    }
}
