package com.init.kwave.trend.service;

import com.init.kwave.trend.client.GeminiTrendClient.TranslationDraft;
import com.init.kwave.trend.dto.TrendCandidateApproveRequest;
import com.init.kwave.trend.dto.TrendCandidateEvidence;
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

import java.net.URI;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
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

    // 대표 기사 판단에 쓰는 후보 값 (트랜잭션 밖에서 외부 호출을 하므로 엔티티 대신 값으로 넘긴다)
    public record CandidateSnapshot(Integer candidateId, String name, String category, List<String> keywords,
                                    String description, String articleUrl, List<TrendCandidateEvidence> evidence,
                                    boolean confirmed, LocalDateTime articleCheckedAt, LocalDate lastSeenOn,
                                    java.math.BigDecimal searchScore) {
    }

    // 대기 후보를 이만큼 지나도록 자동 승인 조건을 못 채우면 정리한다 (#131)
    static final int EXPIRE_DAYS = 14;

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

    /** 대표 기사 판단 대상: 대기 중 후보 전부 (#131) **/
    @Transactional(readOnly = true)
    public List<CandidateSnapshot> pendingSnapshots() {
        return candidateRepository.findByStatusOrderByMentionCountDescLastSeenOnDescTrendItemCandidateIdDesc(TrendCandidateStatus.PENDING)
                .stream().map(this::snapshot).toList();
    }

    /** 대기 중 후보 하나 (관리자 승인 직전 대표 기사 판단용) **/
    @Transactional(readOnly = true)
    public CandidateSnapshot pendingSnapshot(Integer candidateId) {
        return snapshot(pending(candidateId));
    }

    /** 대표 기사 판단 결과 저장. 못 찾았으면 기사 주소는 비우고 이유만 남긴다 **/
    @Transactional
    public void saveArticleReview(Integer candidateId, TrendArticlePicker.Result result) {
        TrendItemCandidate candidate = candidateRepository.findById(candidateId)
                .orElseThrow(() -> new EntityNotFoundException("존재하지 않는 후보입니다: " + candidateId));
        candidate.applyArticleReview(result.found() ? result.url() : null, result.review(LocalDateTime.now(trendClock)));
    }

    /** 서버가 자동으로 거절한다 (대표 기사 없음 등). 사람이 고르는 이유가 아니라 reject() 와 따로 둔다 **/
    @Transactional
    public void rejectAutomatically(Integer candidateId, TrendRejectReason reason) {
        if (!reason.automatic()) {
            throw new IllegalArgumentException("자동 거절 이유가 아닙니다: " + reason);
        }
        pending(candidateId).reject(LocalDateTime.now(trendClock), reason);
    }

    /** 14일 동안 자동 승인 조건을 못 채운 대기 후보를 정리한다 (EXPIRED, 다시 수집되면 대기로 돌아온다). 정리한 수 **/
    @Transactional
    public int expireStale() {
        LocalDate limit = LocalDate.now(trendClock).minusDays(EXPIRE_DAYS);
        LocalDateTime now = LocalDateTime.now(trendClock);
        int expired = 0;
        for (TrendItemCandidate c : candidateRepository.findByStatusOrderByMentionCountDescLastSeenOnDescTrendItemCandidateIdDesc(
                TrendCandidateStatus.PENDING)) {
            if (!c.getFirstSeenOn().isAfter(limit)) {
                c.reject(now, TrendRejectReason.EXPIRED);
                expired++;
            }
        }
        return expired;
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
        // 링크: 관리자가 직접 넣은 링크 → 대표 기사 → (대표 기사 판단을 못 했을 때만) 첫 근거 기사
        String manualUrl = validUrl(request.manualReferenceUrl());
        String referenceUrl = manualUrl != null ? manualUrl
                : candidate.getArticleUrl() != null ? candidate.getArticleUrl() : firstEvidenceUrl(candidate);
        TrendItem item = itemRepository.save(TrendItem.builder()
                .externalItemId(String.format(CANDIDATE_ITEM_ID, candidateId))
                .source(TrendItemSource.CANDIDATE)
                .name(candidate.getName()).nameRomanized(candidate.getNameRomanized()).category(candidate.getCategory())
                .searchKeywords(candidate.getSearchKeywords()).description(candidate.getDescription())
                .example(candidate.getExample()).exampleRomanized(candidate.getExampleRomanized())
                .referenceUrl(referenceUrl)
                .imageUrl(withImage ? candidate.getImageUrl() : null)
                .imageAuthor(withImage ? candidate.getImageAuthor() : null)
                .imageLicense(withImage ? candidate.getImageLicense() : null)
                .imageSourceUrl(withImage ? candidate.getImageSourceUrl() : null)
                .startedOn(candidate.getFirstSeenOn())
                .build());
        if (manualUrl != null) {
            item.changeReferenceUrl(manualUrl);
        } else if (candidate.getArticleUrl() != null) {
            item.applyArticleReview(null, candidate.getArticleReview());
        }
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

    private CandidateSnapshot snapshot(TrendItemCandidate c) {
        return new CandidateSnapshot(c.getTrendItemCandidateId(), c.getName(), c.getCategory().name(),
                TrendArticlePicker.withRomanized(Arrays.stream(c.getSearchKeywords().split("\\|")).map(String::trim)
                        .filter(k -> !k.isEmpty()).toList(), c.getNameRomanized()),
                c.getDescription(), c.getArticleUrl(), writer.readEvidence(c.getEvidence()), c.hasConfirmedArticle(),
                c.getArticleReview() == null ? null : c.getArticleReview().getArticleCheckedAt(), c.getLastSeenOn(),
                c.getSearchScore());
    }

    /** 관리자가 넣은 링크 검사: http/https 주소만 받는다. 비었으면 null **/
    static String validUrl(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(url.trim());
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if ((scheme.equals("http") || scheme.equals("https")) && uri.getHost() != null && url.length() <= 500) {
                return url.trim();
            }
        } catch (IllegalArgumentException ignored) {
            // 아래에서 400
        }
        throw new IllegalArgumentException("링크는 http 또는 https 주소여야 합니다: " + url);
    }

    private String firstEvidenceUrl(TrendItemCandidate candidate) {
        return writer.readEvidence(candidate.getEvidence()).stream()
                .map(e -> e.url())
                .filter(url -> url != null && !url.isBlank())
                .findFirst().orElse(null);
    }
}
