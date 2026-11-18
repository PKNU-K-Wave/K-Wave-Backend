package com.init.kwave.trend.repository;

import com.init.kwave.trend.entity.TrendItemTranslation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface TrendItemTranslationRepository extends JpaRepository<TrendItemTranslation, TrendItemTranslation.Key> {

    List<TrendItemTranslation> findByTrendItemIdInAndLanguage(Collection<Integer> trendItemIds, String language);
}
