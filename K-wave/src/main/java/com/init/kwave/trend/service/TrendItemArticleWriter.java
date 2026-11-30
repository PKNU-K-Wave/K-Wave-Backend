package com.init.kwave.trend.service;

import com.init.kwave.trend.dto.TrendCandidateEvidence;
import com.init.kwave.trend.dto.TrendItemAdminResponse;
import com.init.kwave.trend.dto.TrendItemCheckLogResponse;
import com.init.kwave.trend.entity.TrendCandidateStatus;
import com.init.kwave.trend.entity.TrendItem;
import com.init.kwave.trend.entity.TrendItemCheckLog;
import com.init.kwave.trend.entity.TrendRejectReason;
import com.init.kwave.trend.repository.TrendItemCandidateRepository;
import com.init.kwave.trend.repository.TrendItemCheckLogRepository;
import com.init.kwave.trend.repository.TrendItemRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

// 공개 아이템 자동 점검의 DB 단계 (#131). 외부 호출은 TrendItemArticleChecker 가 트랜잭션 밖에서 끝낸다
@Service
@RequiredArgsConstructor
public class TrendItemArticleWriter {

    private final TrendItemRepository itemRepository;
    private final TrendItemCandidateRepository candidateRepository;
    private final TrendItemCheckLogRepository logRepository;
    private final TrendCandidateWriter candidateWriter;

    // 점검에 쓰는 아이템 값 (후보 출신이면 근거 기사도 같이)
    public record ItemSnapshot(Integer trendItemId, String externalItemId, String name, String category,
                               List<String> keywords, String description, String referenceUrl, boolean hidden,
                               boolean manual, LocalDateTime checkedAt, List<TrendCandidateEvidence> evidence) {
    }

    @Transactional(readOnly = true)
    public List<ItemSnapshot> snapshots() {
        return itemRepository.findAll().stream()
                .sorted(Comparator.comparing(TrendItem::getTrendItemId))
                .map(this::snapshot).toList();
    }

    @Transactional(readOnly = true)
    public ItemSnapshot snapshot(Integer trendItemId) {
        return snapshot(item(trendItemId));
    }

    /** 점검 결과를 아이템에 반영하고 기록을 남긴다. 내림이면 아이템을 숨기고 후보 출신이면 후보도 거절한다 **/
    @Transactional
    public void apply(Integer trendItemId, TrendItemCheckLog.Outcome outcome, TrendArticlePicker.Result result,
                      LocalDateTime checkedAt) {
        TrendItem item = item(trendItemId);
        switch (outcome) {
            case KEPT -> item.applyArticleReview(null, result.review(checkedAt));
            case REPLACED -> item.applyArticleReview(result.url(), result.review(checkedAt));
            case HIDDEN_NO_ARTICLE, HIDDEN_MISMATCH -> {
                item.applyArticleReview(null, result.review(checkedAt));
                item.hide();
                TrendRejectReason reason = outcome == TrendItemCheckLog.Outcome.HIDDEN_NO_ARTICLE
                        ? TrendRejectReason.NO_ARTICLE : TrendRejectReason.DESCRIPTION_MISMATCH;
                candidateRepository.findByTrendItemId(trendItemId)
                        .filter(c -> c.getStatus() == TrendCandidateStatus.APPROVED)
                        .ifPresent(c -> c.reject(checkedAt, reason));
            }
        }
        logRepository.save(new TrendItemCheckLog(trendItemId, checkedAt, outcome, result.url(), result.title(),
                result.reason(), result.verdict()));
    }

    /** 관리자가 링크를 직접 바꾼다 (자동 점검이 바꾸거나 내리지 않게 표시) **/
    @Transactional
    public TrendItemAdminResponse changeReference(Integer trendItemId, String url) {
        TrendItem item = item(trendItemId);
        item.changeReferenceUrl(TrendCandidateService.validUrl(url));
        return TrendItemAdminResponse.from(item);
    }

    @Transactional(readOnly = true)
    public List<TrendItemAdminResponse> items() {
        return itemRepository.findAll().stream()
                .sorted(Comparator.comparing(TrendItem::getTrendItemId))
                .map(TrendItemAdminResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public TrendItemAdminResponse adminItem(Integer trendItemId) {
        return TrendItemAdminResponse.from(item(trendItemId));
    }

    @Transactional(readOnly = true)
    public List<TrendItemCheckLogResponse> recentLogs() {
        Map<Integer, String> names = itemRepository.findAll().stream()
                .collect(Collectors.toMap(TrendItem::getTrendItemId, TrendItem::getName));
        return logRepository.findTop100ByOrderByCheckedAtDescTrendItemCheckLogIdDesc().stream()
                .map(log -> TrendItemCheckLogResponse.from(log, names.get(log.getTrendItemId())))
                .toList();
    }

    private ItemSnapshot snapshot(TrendItem item) {
        List<TrendCandidateEvidence> evidence = candidateRepository.findByTrendItemId(item.getTrendItemId())
                .map(c -> candidateWriter.readEvidence(c.getEvidence())).orElse(List.of());
        return new ItemSnapshot(item.getTrendItemId(), item.getExternalItemId(), item.getName(), item.getCategory().name(),
                TrendArticlePicker.withRomanized(item.keywords(), item.getNameRomanized()), item.getDescription(),
                item.getReferenceUrl(), item.isHidden(), item.isReferenceManual(),
                item.getArticleReview() == null ? null : item.getArticleReview().getArticleCheckedAt(), evidence);
    }

    private TrendItem item(Integer trendItemId) {
        return itemRepository.findById(trendItemId)
                .orElseThrow(() -> new EntityNotFoundException("존재하지 않는 유행 아이템입니다: " + trendItemId));
    }
}
