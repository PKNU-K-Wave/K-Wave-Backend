package com.init.kwave.trend.service;

import com.init.kwave.trend.client.GeminiTrendClient;
import com.init.kwave.trend.client.GeminiTrendClient.TranslationDraft;
import com.init.kwave.trend.dto.TrendCandidateApproveRequest;
import com.init.kwave.trend.dto.TrendCandidateApproveResult;
import com.init.kwave.trend.entity.TrendRejectReason;
import com.init.kwave.trend.service.TrendCandidateService.ApprovedItem;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// 승인 버튼 한 번으로: (관리자 승인이면 대표 기사 판단) → 아이템 등록 → en/ja/zh 자동 번역 → 데이터랩 검색 추이·배지 계산.
// 대표 기사를 못 찾으면 승인 대신 거절(NO_ARTICLE). 등록 뒤 번역·추이는 실패해도 경고만 남긴다 (추이는 다음 정기 갱신 때 다시 계산)
@Slf4j
@Service
@RequiredArgsConstructor
public class TrendCandidateApprover {

    private final TrendCandidateService candidateService;
    private final GeminiTrendClient gemini;
    private final TrendItemRefresher refresher;
    private final TrendCandidateArticleReviewer articleReviewer;

    public TrendCandidateApproveResult approve(Integer candidateId, TrendCandidateApproveRequest request) {
        return approve(candidateId, request, false);
    }

    /**
     * auto 는 자동 승인 여부 (사람이 누른 승인과 같은 과정, 후보에 자동 승인으로 기록).
     * 자동 승인은 이미 대표 기사가 확인된 후보만 오므로 다시 고르지 않는다. 관리자 승인은 링크를 직접 넣지 않았으면
     * 대표 기사를 다시 고르고, 못 찾으면 거절한다 (#131)
     **/
    public TrendCandidateApproveResult approve(Integer candidateId, TrendCandidateApproveRequest request, boolean auto) {
        TrendCandidateApproveRequest edits = request == null ? TrendCandidateApproveRequest.asIs() : request;
        List<String> warnings = new ArrayList<>();
        if (!auto && edits.manualReferenceUrl() == null) {
            TrendArticlePicker.Result article = articleReviewer.pickFor(candidateId, edits);
            if (article.unavailable()) {
                warnings.add("대표 기사 판단 못 함, 저장된 대표 기사(없으면 첫 근거 기사)로 등록: " + article.reason());
            } else {
                candidateService.saveArticleReview(candidateId, article);
                if (!article.found()) {
                    candidateService.rejectAutomatically(candidateId, TrendRejectReason.NO_ARTICLE);
                    return TrendCandidateApproveResult.rejected(candidateId, TrendRejectReason.NO_ARTICLE,
                            "대표 기사를 찾지 못해 거절함: " + article.reason());
                }
            }
        }
        ApprovedItem item = candidateService.register(candidateId, edits, auto);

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
                trend.map(TrendBadgeCalculator.Result::status).orElse(null), warnings, null);
    }
}
