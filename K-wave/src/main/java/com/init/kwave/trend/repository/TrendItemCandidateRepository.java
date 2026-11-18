package com.init.kwave.trend.repository;

import com.init.kwave.trend.entity.TrendCandidateStatus;
import com.init.kwave.trend.entity.TrendItemCandidate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TrendItemCandidateRepository extends JpaRepository<TrendItemCandidate, Integer> {

    Optional<TrendItemCandidate> findByNormalizedName(String normalizedName);

    // 언급이 많은 것, 최근에 잡힌 것부터
    List<TrendItemCandidate> findByStatusOrderByMentionCountDescLastSeenOnDescTrendItemCandidateIdDesc(TrendCandidateStatus status);
}
