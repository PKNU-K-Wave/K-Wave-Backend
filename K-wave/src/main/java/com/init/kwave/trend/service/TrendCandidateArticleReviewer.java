package com.init.kwave.trend.service;

import com.init.kwave.trend.dto.TrendCandidateApproveRequest;
import com.init.kwave.trend.service.TrendCandidateService.CandidateSnapshot;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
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

    public record ReviewSummary(int reviewed, int found) {
    }

    /**
     * 대기 후보마다 대표 기사를 고른다 (매일 수집 뒤). 이미 대표 기사가 있고 설명이 확인된 후보,
     * 오늘 이미 판단한 후보는 건너뛴다. 못 찾은 후보는 거절하지 않고 다음 날 다시 판단한다
     **/
    public ReviewSummary reviewPending(List<String> errors) {
        LocalDate today = LocalDate.now(clock);
        int reviewed = 0, found = 0;
        for (CandidateSnapshot c : candidateService.pendingSnapshots()) {
            if (c.confirmed() || c.articleCheckedAt() != null && c.articleCheckedAt().toLocalDate().equals(today)) {
                continue;
            }
            TrendArticlePicker.Result result = picker.pick(request(c, null));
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
