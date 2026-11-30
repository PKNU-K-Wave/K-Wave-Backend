package com.init.kwave.trend.service;

import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.trend.dto.TrendItemDetailResponse;
import com.init.kwave.trend.dto.TrendItemResponse;
import com.init.kwave.trend.entity.TrendBadge;
import com.init.kwave.trend.entity.TrendItem;
import com.init.kwave.trend.entity.TrendItemSearchPoint;
import com.init.kwave.trend.entity.TrendItemStatus;
import com.init.kwave.trend.entity.TrendItemTranslation;
import com.init.kwave.trend.repository.TrendItemRepository;
import com.init.kwave.trend.repository.TrendItemSearchPointRepository;
import com.init.kwave.trend.repository.TrendItemTranslationRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TrendItemService {

    // 카드 그래프에 보여 줄 최근 주 수
    static final int RECENT_WEEKS = 8;

    // 유행 중 목록: 급상승 → 유행 중 → 끝물 → 아직 추이 없음, 같은 배지면 최근에 시작한 것부터
    private static final Comparator<TrendItem> ACTIVE_ORDER = Comparator
            .comparing((TrendItem item) -> item.getBadge() == null ? TrendBadge.values().length : item.getBadge().ordinal())
            .thenComparing(TrendItem::getStartedOn, Comparator.reverseOrder())
            .thenComparing(TrendItem::getTrendItemId);
    private static final Comparator<TrendItem> PAST_ORDER = Comparator
            .comparing(TrendItem::getStartedOn, Comparator.reverseOrder())
            .thenComparing(TrendItem::getTrendItemId);

    private final TrendItemRepository itemRepository;
    private final TrendItemTranslationRepository translationRepository;
    private final TrendItemSearchPointRepository pointRepository;

    public List<TrendItemResponse> getItems(TrendItemStatus status, String language) {
        List<TrendItem> items = itemRepository.findByStatus(status).stream()
                .sorted(status == TrendItemStatus.ACTIVE ? ACTIVE_ORDER : PAST_ORDER)
                .toList();
        if (items.isEmpty()) {
            return List.of();
        }
        List<Integer> ids = items.stream().map(TrendItem::getTrendItemId).toList();
        Map<Integer, TrendItemTranslation> translations = translations(ids, language);
        Map<Integer, List<BigDecimal>> ratios = pointRepository.findByTrendItemIdInOrderByWeekStartAsc(ids).stream()
                .collect(Collectors.groupingBy(TrendItemSearchPoint::getTrendItemId,
                        Collectors.mapping(TrendItemSearchPoint::getRatio, Collectors.toList())));
        return items.stream()
                .map(item -> TrendItemResponse.from(item, translations.get(item.getTrendItemId()),
                        lastWeeks(ratios.getOrDefault(item.getTrendItemId(), List.of()))))
                .toList();
    }

    public TrendItemDetailResponse getItem(Integer trendItemId, String language) {
        // 내린 아이템은 없는 것처럼 다룬다
        TrendItem item = itemRepository.findById(trendItemId)
                .filter(found -> !found.isHidden())
                .orElseThrow(() -> new EntityNotFoundException("존재하지 않는 유행 아이템입니다."));
        List<TrendItemSearchPoint> points = pointRepository.findByTrendItemIdOrderByWeekStartAsc(trendItemId);
        TrendItemResponse card = TrendItemResponse.from(item, translations(List.of(trendItemId), language).get(trendItemId),
                lastWeeks(points.stream().map(TrendItemSearchPoint::getRatio).toList()));
        return TrendItemDetailResponse.of(item, card, points);
    }

    // 한국어 요청이면 원문을 쓰므로 비어 있다
    private Map<Integer, TrendItemTranslation> translations(List<Integer> ids, String language) {
        if (SupportedLanguage.KOREAN.equals(language)) {
            return Map.of();
        }
        return translationRepository.findByTrendItemIdInAndLanguage(ids, language).stream()
                .collect(Collectors.toMap(TrendItemTranslation::getTrendItemId, Function.identity()));
    }

    private static List<BigDecimal> lastWeeks(List<BigDecimal> ratios) {
        return ratios.subList(Math.max(0, ratios.size() - RECENT_WEEKS), ratios.size());
    }
}
