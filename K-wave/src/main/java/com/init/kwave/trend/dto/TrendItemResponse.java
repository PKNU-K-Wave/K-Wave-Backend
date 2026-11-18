package com.init.kwave.trend.dto;

import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.trend.entity.TrendBadge;
import com.init.kwave.trend.entity.TrendItem;
import com.init.kwave.trend.entity.TrendItemCategory;
import com.init.kwave.trend.entity.TrendItemStatus;
import com.init.kwave.trend.entity.TrendItemTranslation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

// 유행 아이템 카드. 이름·설명·예문 뜻은 요청 언어(번역이 없으면 한국어), 예문은 늘 한국어 + 로마자
public record TrendItemResponse(
        Integer trendItemId,
        String name,
        // 이름·설명을 실제로 보여 준 언어. 번역이 없어 한국어로 대신 보여 주면 ko
        String resolvedLanguage,
        // 이름·설명·예문 뜻이 사람 검수 전 자동 번역이면 true (후보 승인 시 서버가 만든 번역)
        boolean machineTranslated,
        String nameKo,
        String nameRomanized,
        TrendItemCategory category,
        String description,
        String example,
        String exampleRomanized,
        // 요청 언어로 된 예문 뜻 (한국어 요청이나 번역이 없으면 null)
        String exampleMeaning,
        String imageUrl,
        // 검색 추이를 아직 받지 않았으면 null
        TrendBadge badge,
        TrendItemStatus status,
        // 최근 8주 검색 비율 (그래프용, 오래된 주부터)
        List<BigDecimal> recentRatios,
        LocalDate trendUpdatedOn
) {
    public static TrendItemResponse from(TrendItem item, TrendItemTranslation translation, List<BigDecimal> recentRatios) {
        boolean translated = translation != null;
        return new TrendItemResponse(
                item.getTrendItemId(),
                translated ? translation.getName() : item.getName(),
                translated ? translation.getLanguage() : SupportedLanguage.KOREAN,
                translated && translation.isMachineTranslated(),
                item.getName(),
                item.getNameRomanized(),
                item.getCategory(),
                translated && translation.getDescription() != null ? translation.getDescription() : item.getDescription(),
                item.getExample(),
                item.getExampleRomanized(),
                translated ? translation.getExampleMeaning() : null,
                item.getImageUrl(),
                item.getBadge(),
                item.getStatus(),
                recentRatios,
                item.getTrendUpdatedOn());
    }
}
