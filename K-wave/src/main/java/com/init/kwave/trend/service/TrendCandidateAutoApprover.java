package com.init.kwave.trend.service;

import com.init.kwave.trend.dto.TrendCandidateApproveRequest;
import com.init.kwave.trend.service.TrendCandidateService.AutoApprovable;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

// 매일 수집 뒤 자동 승인 조건(TrendAutoApprovePolicy)을 만족하는 대기 후보를 사람이 승인할 때와 같은 로직으로 승인한다.
// KWAVE_TREND_AUTO_APPROVE=false 면 AI 추천만 저장하고 승인하지 않는다 (기본 켜짐)
@Slf4j
@Service
public class TrendCandidateAutoApprover {

    private final TrendCandidateService candidateService;
    private final TrendCandidateApprover approver;
    private final boolean enabled;

    public TrendCandidateAutoApprover(TrendCandidateService candidateService, TrendCandidateApprover approver,
                                      @Value("${KWAVE_TREND_AUTO_APPROVE:true}") boolean enabled) {
        this.candidateService = candidateService;
        this.approver = approver;
        this.enabled = enabled;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** 자동 승인한 후보 이름. 한 후보가 실패해도 나머지는 계속하고 실패는 errors 에 남긴다 **/
    public List<String> run(List<String> errors) {
        if (!enabled) {
            return List.of();
        }
        List<String> approved = new ArrayList<>();
        for (AutoApprovable candidate : candidateService.autoApprovable()) {
            try {
                approver.approve(candidate.candidateId(), TrendCandidateApproveRequest.asIs(), true);
                approved.add(candidate.name());
            } catch (Exception e) {
                log.warn("유행 후보 '{}' 자동 승인 실패: {}", candidate.name(), e.getMessage());
                errors.add("자동 승인 실패 '" + candidate.name() + "': " + e.getMessage());
            }
        }
        if (!approved.isEmpty()) {
            log.info("유행 후보 자동 승인: {}", approved);
        }
        return approved;
    }
}
