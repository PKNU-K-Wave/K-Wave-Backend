package com.init.kwave.trend.service;

import com.init.kwave.trend.client.GeminiTrendClient.TranslationDraft;
import com.init.kwave.trend.dto.TrendCandidateApproveRequest;
import com.init.kwave.trend.dto.TrendCandidateResponse;
import com.init.kwave.trend.entity.TrendCandidateStatus;
import com.init.kwave.trend.entity.TrendItem;
import com.init.kwave.trend.entity.TrendItemCandidate;
import com.init.kwave.trend.entity.TrendItemSource;
import com.init.kwave.trend.entity.TrendItemTranslation;
import com.init.kwave.trend.entity.TrendRejectReason;
import com.init.kwave.trend.repository.TrendItemCandidateRepository;
import com.init.kwave.trend.repository.TrendItemRepository;
import com.init.kwave.trend.repository.TrendItemTranslationRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

// 후보 조회·거절, 승인 중 DB 단계 (번역·검색 추이는 TrendCandidateApprover 가 트랜잭션 밖에서 부른다)
@Service
@RequiredArgsConstructor
public class TrendCandidateService {

    // 후보에서 만든 아이템 ID 는 C + 후보 번호 (CSV 아이템 T0001 과 겹치지 않게)
    private static final String CANDIDATE_ITEM_ID = "C%04d";

    public record ApprovedItem(Integer trendItemId, String externalItemId, String name, String category,
                               String description, String example) {
    }

    // 자동 승인할 대기 후보
    public record AutoApprovable(Integer candidateId, String name) {
    }

    private final TrendItemCandidateRepository candidateRepository;
    private final TrendItemRepository itemRepository;
    private final TrendItemTranslationRepository translationRepository;
    private final TrendCandidateWriter writer;
    private final Clock trendClock;

    // 검색량 점수 높은 순, 점수 없는 후보는 뒤로. 같으면 저장소 정렬(언급 많은 것, 최근에 잡힌 것) 유지
    private static final Comparator<TrendItemCandidate> BY_SEARCH_SCORE = Comparator.comparing(
            TrendItemCandidate::getSearchScore, Comparator.nullsLast(Comparator.reverseOrder()));

    @Transactional(readOnly = true)
    public List<TrendCandidateResponse> getCandidates(TrendCandidateStatus status) {
        return candidateRepository.findByStatusOrderByMentionCountDescLastSeenOnDescTrendItemCandidateIdDesc(status).stream()
                .sorted(BY_SEARCH_SCORE)
                .map(c -> TrendCandidateResponse.from(c, writer.readEvidence(c.getEvidence())))
                .toList();
    }

    /** 점수가 없는 대기 후보 (기존 후보 정리 대상) **/
    @Transactional(readOnly = true)
    public List<TrendItemCandidate> pendingWithoutScore() {
        return candidateRepository.findByStatusOrderByMentionCountDescLastSeenOnDescTrendItemCandidateIdDesc(TrendCandidateStatus.PENDING)
                .stream().filter(c -> c.getSearchScore() == null).toList();
    }

    /** 점수를 저장하고, 기준 미달이면 거절한다 (같은 이름은 다시 올라오지 않음). 거절했으면 true **/
    @Transactional
    public boolean applyScore(Integer candidateId, double score) {
        TrendItemCandidate candidate = candidateRepository.findById(candidateId)
                .orElseThrow(() -> new EntityNotFoundException("존재하지 않는 후보입니다: " + candidateId));
        candidate.updateSearchScore(score);
        if (candidate.getStatus() == TrendCandidateStatus.PENDING && !TrendSearchScorer.passes(score)) {
            candidate.reject(LocalDateTime.now(trendClock), TrendRejectReason.LOW_SEARCH);
            return true;
        }
        return false;
    }

    /** 자동 승인 조건을 만족하는 대기 후보 (검색 관심도 높은 순) **/
    @Transactional(readOnly = true)
    public List<AutoApprovable> autoApprovable() {
        return candidateRepository.findByStatusOrderByMentionCountDescLastSeenOnDescTrendItemCandidateIdDesc(TrendCandidateStatus.PENDING)
                .stream()
                .filter(TrendAutoApprovePolicy::eligible)
                .sorted(BY_SEARCH_SCORE)
                .map(c -> new AutoApprovable(c.getTrendItemCandidateId(), c.getName()))
                .toList();
    }

    @Transactional
    public TrendCandidateResponse reject(Integer candidateId) {
        return reject(candidateId, null);
    }

    /** 거절한다. 이유는 비워도 되고, 사람이 고를 수 있는 이유만 받는다 (다음 Gemini 판단의 예시가 된다) **/
    @Transactional
    public TrendCandidateResponse reject(Integer candidateId, TrendRejectReason reason) {
        if (reason != null && !reason.selectable()) {
            throw new IllegalArgumentException("거절 이유로 고를 수 없는 값입니다: " + reason);
        }
        TrendItemCandidate candidate = pending(candidateId);
        candidate.reject(LocalDateTime.now(trendClock), reason);
        return TrendCandidateResponse.from(candidate, writer.readEvidence(candidate.getEvidence()));
    }

    /** 승인한 후보를 내린다: 아이템은 숨기고(공개 API 에서 빠짐) 후보는 거절(WITHDRAWN)로 바꾼다 **/
    @Transactional
    public TrendCandidateResponse withdraw(Integer candidateId) {
        TrendItemCandidate candidate = candidateRepository.findById(candidateId)
                .orElseThrow(() -> new EntityNotFoundException("존재하지 않는 후보입니다: " + candidateId));
        if (candidate.getStatus() != TrendCandidateStatus.APPROVED) {
            throw new IllegalArgumentException("승인한 후보만 내릴 수 있습니다: " + candidate.getStatus());
        }
        if (candidate.getTrendItemId() != null) {
            itemRepository.findById(candidate.getTrendItemId()).ifPresent(TrendItem::hide);
        }
        candidate.withdraw(LocalDateTime.now(trendClock));
        return TrendCandidateResponse.from(candidate, writer.readEvidence(candidate.getEvidence()));
    }

    @Transactional
    public ApprovedItem register(Integer candidateId, TrendCandidateApproveRequest request) {
        return register(candidateId, request, false);
    }

    /** 고친 값을 반영하고 유행 아이템으로 등록한다. 같은 이름의 아이템이 이미 있으면 거절. auto 는 자동 승인 여부 **/
    @Transactional
    public ApprovedItem register(Integer candidateId, TrendCandidateApproveRequest request, boolean auto) {
        TrendItemCandidate candidate = pending(candidateId);
        candidate.edit(request.name(), request.category(), request.nameRomanized(), request.searchKeywords(),
                request.description(), request.example(), request.exampleRomanized());
        boolean duplicate = itemRepository.findAll().stream()
                .anyMatch(item -> TrendItemCandidate.normalize(item.getName()).equals(candidate.getNormalizedName()));
        if (duplicate) {
            throw new IllegalArgumentException("같은 이름의 유행 아이템이 이미 있습니다: " + candidate.getName());
        }
        boolean withImage = request.imageWanted() && candidate.getImageUrl() != null;
        TrendItem item = itemRepository.save(TrendItem.builder()
                .externalItemId(String.format(CANDIDATE_ITEM_ID, candidateId))
                .source(TrendItemSource.CANDIDATE)
                .name(candidate.getName()).nameRomanized(candidate.getNameRomanized()).category(candidate.getCategory())
                .searchKeywords(candidate.getSearchKeywords()).description(candidate.getDescription())
                .example(candidate.getExample()).exampleRomanized(candidate.getExampleRomanized())
                .referenceUrl(firstEvidenceUrl(candidate))
                .imageUrl(withImage ? candidate.getImageUrl() : null)
                .imageAuthor(withImage ? candidate.getImageAuthor() : null)
                .imageLicense(withImage ? candidate.getImageLicense() : null)
                .imageSourceUrl(withImage ? candidate.getImageSourceUrl() : null)
                .startedOn(candidate.getFirstSeenOn())
                .build());
        candidate.approve(item.getTrendItemId(), LocalDateTime.now(trendClock), auto);
        return new ApprovedItem(item.getTrendItemId(), item.getExternalItemId(), item.getName(), item.getCategory().name(),
                item.getDescription(), item.getExample());
    }

    /** 자동 번역 저장 (검수 전 표시) **/
    @Transactional
    public void saveMachineTranslations(Integer trendItemId, Map<String, TranslationDraft> translations) {
        translations.forEach((language, t) -> translationRepository.save(
                TrendItemTranslation.machine(trendItemId, language, t.name(), t.description(), t.exampleMeaning())));
    }

    private TrendItemCandidate pending(Integer candidateId) {
        TrendItemCandidate candidate = candidateRepository.findById(candidateId)
                .orElseThrow(() -> new EntityNotFoundException("존재하지 않는 후보입니다: " + candidateId));
        if (candidate.getStatus() != TrendCandidateStatus.PENDING) {
            throw new IllegalArgumentException("이미 검토한 후보입니다: " + candidate.getStatus());
        }
        return candidate;
    }

    private String firstEvidenceUrl(TrendItemCandidate candidate) {
        return writer.readEvidence(candidate.getEvidence()).stream()
                .map(e -> e.url())
                .filter(url -> url != null && !url.isBlank())
                .findFirst().orElse(null);
    }
}
