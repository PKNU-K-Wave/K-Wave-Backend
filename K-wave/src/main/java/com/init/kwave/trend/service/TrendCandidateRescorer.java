package com.init.kwave.trend.service;

import com.init.kwave.trend.client.NaverDataLabClient;
import com.init.kwave.trend.dto.TrendCandidateRescoreResult;
import com.init.kwave.trend.entity.TrendItemCandidate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

// 검색량 기준이 생기기 전에 쌓인 대기 후보를 한 번 정리한다: 점수를 매겨 기준 미달은 거절.
// 데이터랩 호출은 트랜잭션 밖에서 하고, 저장·거절만 후보마다 따로 트랜잭션으로 한다
@Slf4j
@Service
@RequiredArgsConstructor
public class TrendCandidateRescorer {

    private final TrendCandidateService candidateService;
    private final TrendSearchScorer scorer;
    private final NaverDataLabClient dataLab;

    public TrendCandidateRescoreResult rescorePending() {
        if (!dataLab.isEnabled()) {
            return new TrendCandidateRescoreResult(false, 0, 0, List.of(), List.of());
        }
        List<TrendItemCandidate> candidates = candidateService.pendingWithoutScore();
        int kept = 0;
        List<String> rejected = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        for (TrendItemCandidate candidate : candidates) {
            List<String> keywords = Arrays.stream(candidate.getSearchKeywords().split("\\|"))
                    .map(String::trim).filter(k -> !k.isEmpty()).toList();
            Optional<Double> score = scorer.score(candidate.getName(), keywords);
            if (score.isEmpty()) {
                failed.add(candidate.getName());
                continue;
            }
            if (candidateService.applyScore(candidate.getTrendItemCandidateId(), score.get())) {
                rejected.add(candidate.getName());
            } else {
                kept++;
            }
        }
        TrendCandidateRescoreResult result = new TrendCandidateRescoreResult(true, candidates.size(), kept, rejected, failed);
        log.info("대기 후보 검색량 정리: {}", result);
        return result;
    }
}
