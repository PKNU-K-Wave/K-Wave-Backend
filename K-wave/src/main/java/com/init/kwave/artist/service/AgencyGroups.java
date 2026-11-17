package com.init.kwave.artist.service;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

// 여러 레이블로 갈라진 그룹사를 하나로 묶는 매핑. 원본 agency 표기 그대로 적는다
// (원본에 꼬리표가 빠지거나 한·영 표기가 섞여 있어 "(HYBE)" 문자열만으로는 묶을 수 없다)
// 그 외 소속사는 원본 표기 하나가 곧 소속사라 여기에 넣지 않는다
public final class AgencyGroups {

    private static final Map<String, Set<String>> GROUPS = Map.of(
            "HYBE", Set.of(
                    "빅히트뮤직(HYBE)",
                    "플레디스엔터테인먼트(HYBE)",
                    "KOZ엔터테인먼트(HYBE)",
                    "쏘스뮤직(HYBE)",
                    "쏘스뮤직",
                    "빌리프랩(HYBE)",
                    "BELIFT LAB(HYBE)",
                    "ADOR"));

    private static final Map<String, String> GROUP_BY_LABEL = GROUPS.entrySet().stream()
            .flatMap(group -> group.getValue().stream().map(label -> Map.entry(label, group.getKey())))
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));

    private AgencyGroups() {
    }

    /** 레이블이 속한 그룹사. 그룹사에 묶이지 않은 소속사는 empty **/
    public static Optional<String> groupOf(String agency) {
        return agency == null ? Optional.empty() : Optional.ofNullable(GROUP_BY_LABEL.get(agency.trim()));
    }

    /** 그룹사 이름이면 소속 레이블 표기 전부, 아니면 empty **/
    public static Optional<Set<String>> labelsOf(String group) {
        return group == null ? Optional.empty() : Optional.ofNullable(GROUPS.get(group.trim()));
    }

    /** 응답에 보여 줄 소속사 이름. 그룹사에 묶이면 그룹사, 아니면 원본 표기 (없으면 null) **/
    public static String displayGroup(String agency) {
        if (agency == null || agency.isBlank()) {
            return null;
        }
        return groupOf(agency).orElse(agency.trim());
    }
}
