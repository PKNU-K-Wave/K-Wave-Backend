package com.init.kwave.trend.repository;

import com.init.kwave.trend.entity.TrendItem;
import com.init.kwave.trend.entity.TrendItemStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TrendItemRepository extends JpaRepository<TrendItem, Integer> {

    Optional<TrendItem> findByExternalItemId(String externalItemId);

    List<TrendItem> findByStatus(TrendItemStatus status);
}
