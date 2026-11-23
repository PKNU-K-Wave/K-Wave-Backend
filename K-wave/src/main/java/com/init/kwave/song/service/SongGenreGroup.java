package com.init.kwave.song.service;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// 곡 장르(song.genre) 원본 값을 대표 장르로 묶는다.
// 원본은 애플 한국·미국 스토어 장르가 섞여 있어(팝/Pop, 힙합/랩/Hip-Hop 등) 응답에서만 대표 장르의 요청 언어 이름으로 바꾼다 (DB·CSV 값은 그대로)
public enum SongGenreGroup {

    // 프론트 곡 카드의 고정 태그 K-POP 과 같은 표기라 태그가 하나로 합쳐진다
    K_POP("K-POP", "K-POP", "K-POP", "K-POP",
            List.of("K-Pop", "한국 음악", "Worldwide")),
    J_POP("J-POP", "J-POP", "J-POP", "J-POP",
            List.of("J-Pop", "가요쿄쿠")),
    POP("팝", "Pop", "ポップ", "流行",
            List.of("팝", "Pop", "틴 팝", "Teen Pop", "만다린 팝", "Mandopop", "스페인어 팝", "인디 팝",
                    "팝/록", "Pop/Rock", "보컬", "싱어송라이터", "Singer/Songwriter")),
    DANCE("댄스", "Dance", "ダンス", "舞曲",
            List.of("댄스", "Dance")),
    R_AND_B("R&B", "R&B", "R&B", "R&B",
            List.of("R&B/소울", "R&B/Soul", "컨템포러리 R&B")),
    HIP_HOP("힙합", "Hip-Hop", "ヒップホップ", "嘻哈",
            List.of("힙합/랩", "힙합", "Hip-Hop", "Hip-Hop/Rap", "한국 힙합", "Korean Hip-Hop", "랩", "Rap",
                    "얼터너티브 랩", "중국 힙합")),
    ROCK("록", "Rock", "ロック", "摇滚",
            List.of("록", "Rock", "한국 록", "Korean Rock", "인디 록", "얼터너티브", "Alternative", "펑크", "Metal")),
    FOLK("포크", "Folk", "フォーク", "民谣",
            List.of("포크", "Folk", "한국 포크 팝")),
    OST("OST", "OST", "OST", "OST",
            List.of("OST", "TV OST", "Soundtrack", "TV Soundtrack", "오리지널 스코어", "뮤지컬", "일본 만화 영화")),
    ELECTRONIC("일렉트로닉", "Electronic", "エレクトロニック", "电子",
            List.of("일렉트로닉", "Electronic", "Electronica", "하우스", "House", "아프로 하우스", "베이스")),
    // 위 어디에도 없는 장르 (재즈, 뉴에이지, 트로트, 크리스마스 등과 앞으로 새로 들어올 값)
    OTHER("기타", "Other", "その他", "其他", List.of());

    private static final Map<String, SongGenreGroup> BY_ORIGINAL = new HashMap<>();

    static {
        for (SongGenreGroup group : values()) {
            group.originals.forEach(original -> BY_ORIGINAL.put(key(original), group));
        }
    }

    private final String nameKo;
    private final String nameEn;
    private final String nameJa;
    private final String nameZh;
    private final List<String> originals;

    SongGenreGroup(String nameKo, String nameEn, String nameJa, String nameZh, List<String> originals) {
        this.nameKo = nameKo;
        this.nameEn = nameEn;
        this.nameJa = nameJa;
        this.nameZh = nameZh;
        this.originals = originals;
    }

    // 원본 장르 값의 대표 장르 (대소문자·앞뒤 공백 무시). 모르는 값은 OTHER, 비었으면 null
    public static SongGenreGroup of(String original) {
        if (original == null || original.isBlank()) {
            return null;
        }
        return BY_ORIGINAL.getOrDefault(key(original), OTHER);
    }

    // 원본 장르 값을 대표 장르의 요청 언어 이름으로 바꾼다. 비었으면 null
    public static String displayName(String original, String language) {
        SongGenreGroup group = of(original);
        return group == null ? null : group.nameFor(language);
    }

    // 요청 언어 이름 (모르는 언어면 영어)
    public String nameFor(String language) {
        return switch (language == null ? "" : language) {
            case "ko" -> nameKo;
            case "ja" -> nameJa;
            case "zh" -> nameZh;
            default -> nameEn;
        };
    }

    private static String key(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
