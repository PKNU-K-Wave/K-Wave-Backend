package com.init.kwave.trend.service;

import com.init.kwave.trend.entity.TrendItemSearchPoint;
import com.init.kwave.trend.repository.TrendItemRepository;
import com.init.kwave.trend.repository.TrendItemSearchPointRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

// 아이템 하나의 검색 추이·배지·상태를 한 번에 저장한다 (데이터랩 호출은 TrendItemRefresher 가 트랜잭션 밖에서 끝낸다)
@Service
@RequiredArgsConstructor
public class TrendItemTrendWriter {

    private final TrendItemRepository itemRepository;
    private final TrendItemSearchPointRepository pointRepository;

    @Transactional
    public void save(Integer trendItemId, List<TrendItemSearchPoint> points, TrendBadgeCalculator.Result result,
                     LocalDate updatedOn) {
        pointRepository.deleteByTrendItemId(trendItemId);
        pointRepository.saveAll(points);
        // delete 가 영속성 컨텍스트를 비우므로 아이템은 그 뒤에 다시 읽는다
        itemRepository.findById(trendItemId)
                .ifPresent(item -> item.applyTrend(result.badge(), result.status(), updatedOn));
    }
}
