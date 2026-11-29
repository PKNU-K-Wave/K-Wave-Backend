package com.init.kwave.trend.service;

import com.init.kwave.trend.client.GeminiTrendClient;
import com.init.kwave.trend.client.GeminiTrendClient.TranslationDraft;
import com.init.kwave.trend.dto.TrendCandidateApproveRequest;
import com.init.kwave.trend.dto.TrendCandidateApproveResult;
import com.init.kwave.trend.service.TrendCandidateService.ApprovedItem;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// 승인 버튼 한 번으로: 아이템 등록 → en/ja/zh 자동 번역 → 데이터랩 검색 추이·배지 계산.
// 등록은 반드시 하고, 번역·추이는 실패해도 경고만 남긴다 (추이는 다음 정기 갱신 때 다시 계산)
@Slf4j
@Service
@RequiredArgsConstructor
public class TrendCandidateApprover {

    private final TrendCandidateService candidateService;
    private final GeminiTrendClient gemini;
    private final TrendItemRefresher refresher;

    public TrendCandidateApproveResult approve(Integer candidateId, TrendCandidateApproveRequest request) {
        return approve(candidateId, request, false);
    }

    /** auto 는 자동 승인 여부 (사람이 누른 승인과 같은 과정, 후보에 자동 승인으로 기록) **/
    public TrendCandidateApproveResult approve(Integer candidateId, TrendCandidateApproveRequest request, boolean auto) {
        ApprovedItem item = candidateService.register(candidateId,
                request == null ? TrendCandidateApproveRequest.asIs() : request, auto);
        List<String> warnings = new ArrayList<>();

        List<String> translated = List.of();
        if (gemini.isEnabled()) {
            try {
                Map<String, TranslationDraft> translations =
                        gemini.translate(item.name(), item.category(), item.description(), item.example());
                candidateService.saveMachineTranslations(item.trendItemId(), translations);
                translated = List.copyOf(translations.keySet());
                if (translated.size() < 3) {
                    warnings.add("번역이 덜 된 언어는 한국어로 보임: " + translated);
                }
            } catch (Exception e) {
                log.warn("유행 아이템 '{}' 번역 실패: {}", item.name(), e.getMessage());
                warnings.add("번역 실패, 한국어로 보임: " + e.getMessage());
            }
        } else {
            warnings.add("GEMINI_API_KEY 없음, 번역 건너뜀");
        }

        Optional<TrendBadgeCalculator.Result> trend = refresher.refreshOne(item.trendItemId());
        if (trend.isEmpty()) {
            warnings.add("검색 추이 계산 못 함, 다음 정기 갱신(월요일) 때 계산");
        }
        return new TrendCandidateApproveResult(candidateId, item.trendItemId(), item.externalItemId(), translated,
                trend.map(TrendBadgeCalculator.Result::badge).orElse(null),
                trend.map(TrendBadgeCalculator.Result::status).orElse(null), warnings);
    }
}
