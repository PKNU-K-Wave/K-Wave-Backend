package com.init.kwave.trend.service;

import com.init.kwave.trend.dto.TrendCandidateApproveRequest;
import com.init.kwave.trend.service.TrendCandidateService.CandidateSnapshot;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

// 대기 후보의 대표 기사를 고르고 설명을 대조한다 (#131). 외부 호출(네이버·기사 페이지·Gemini)은 트랜잭션 밖에서 하고
// 결과만 TrendCandidateService 로 저장한다. 판단을 못 했으면(키 없음·호출 실패) 아무것도 저장하지 않는다
@Slf4j
@Service
public class TrendCandidateArticleReviewer {

    private final TrendCandidateService candidateService;
    private final TrendArticlePicker picker;
    private final Clock clock;

    public TrendCandidateArticleReviewer(TrendCandidateService candidateService, TrendArticlePicker picker, Clock trendClock) {
        this.candidateService = candidateService;
        this.picker = picker;
        this.clock = trendClock;
    }

    // 하루에 대표 기사를 판단할 대기 후보 최대 수 (Gemini 무료 등급 하루 20번 안에서, 8개씩 묶어 2번)
    static final int MAX_DAILY_REVIEW = 16;

    public record ReviewSummary(int reviewed, int found) {
    }

    /**
     * 오늘 새로 잡히거나 다시 잡힌 대기 후보의 대표 기사를 고른다 (매일 수집 뒤, 여러 후보를 한 번에 판단).
     * 이미 대표 기사가 확인된 후보, 오늘 이미 판단한 후보는 건너뛰고, 검색 관심도 높은 후보부터 하루 16개까지.
     * 못 찾은 후보는 거절하지 않고 다음에 다시 잡히면 다시 판단한다
     **/
    public ReviewSummary reviewPending(List<String> errors) {
        LocalDate today = LocalDate.now(clock);
        List<CandidateSnapshot> targets = candidateService.pendingSnapshots().stream()
                .filter(c -> today.equals(c.lastSeenOn()) && !c.confirmed())
                .filter(c -> c.articleCheckedAt() == null || !c.articleCheckedAt().toLocalDate().equals(today))
                .sorted(Comparator.comparing(CandidateSnapshot::searchScore, Comparator.nullsLast(Comparator.<BigDecimal>reverseOrder())))
                .limit(MAX_DAILY_REVIEW)
                .toList();
        List<TrendArticlePicker.Result> results = picker.pickAll(targets.stream().map(c -> request(c, null)).toList());
        int reviewed = 0, found = 0;
        for (int i = 0; i < targets.size(); i++) {
            CandidateSnapshot c = targets.get(i);
            TrendArticlePicker.Result result = results.get(i);
            if (result.unavailable()) {
                errors.add("대표 기사 판단 못 함 '" + c.name() + "': " + result.reason());
                continue;
            }
            candidateService.saveArticleReview(c.candidateId(), result);
            reviewed++;
            found += result.found() ? 1 : 0;
        }
        return new ReviewSummary(reviewed, found);
    }

    /** 관리자 승인 직전: 승인 화면에서 고친 이름·검색어·설명으로 대표 기사를 다시 고른다 **/
    public TrendArticlePicker.Result pickFor(Integer candidateId, TrendCandidateApproveRequest edits) {
        return picker.pick(request(candidateService.pendingSnapshot(candidateId), edits));
    }

    private static TrendArticlePicker.Request request(CandidateSnapshot c, TrendCandidateApproveRequest edits) {
        String name = edits != null && edits.name() != null && !edits.name().isBlank() ? edits.name().trim() : c.name();
        String category = edits != null && edits.category() != null ? edits.category().name() : c.category();
        List<String> keywords = edits != null && edits.searchKeywords() != null && !edits.searchKeywords().isBlank()
                ? List.of(edits.searchKeywords().split("\\|")) : c.keywords();
        String description = edits != null && edits.description() != null ? edits.description() : c.description();
        return new TrendArticlePicker.Request(name, category, keywords, description, c.articleUrl(), c.evidence());
    }
}
