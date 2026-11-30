package com.init.kwave.trend.repository;

import com.init.kwave.trend.entity.TrendCandidateStatus;
import com.init.kwave.trend.entity.TrendItemCandidate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TrendItemCandidateRepository extends JpaRepository<TrendItemCandidate, Integer> {

    Optional<TrendItemCandidate> findByNormalizedName(String normalizedName);

    // 아이템을 만든 후보 (CSV 아이템은 없음)
    Optional<TrendItemCandidate> findByTrendItemId(Integer trendItemId);

    // 언급이 많은 것, 최근에 잡힌 것부터
    List<TrendItemCandidate> findByStatusOrderByMentionCountDescLastSeenOnDescTrendItemCandidateIdDesc(TrendCandidateStatus status);

    // 검토한 후보를 최근 검토 순으로 (Gemini 판단 예시용)
    List<TrendItemCandidate> findByStatusInOrderByReviewedAtDescTrendItemCandidateIdDesc(Collection<TrendCandidateStatus> statuses);
}
