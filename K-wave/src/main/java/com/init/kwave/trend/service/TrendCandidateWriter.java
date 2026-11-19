package com.init.kwave.trend.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.init.kwave.trend.client.GeminiTrendClient.CandidateDraft;
import com.init.kwave.trend.client.WikimediaImageClient.Image;
import com.init.kwave.trend.dto.TrendCandidateEvidence;
import com.init.kwave.trend.entity.TrendCandidateStatus;
import com.init.kwave.trend.entity.TrendItem;
import com.init.kwave.trend.entity.TrendItemCandidate;
import com.init.kwave.trend.entity.TrendItemCategory;
import com.init.kwave.trend.repository.TrendItemCandidateRepository;
import com.init.kwave.trend.repository.TrendItemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// 후보 저장 (외부 호출은 TrendCandidateCollector 가 트랜잭션 밖에서 끝낸다)
@Service
@RequiredArgsConstructor
public class TrendCandidateWriter {

    // 후보 하나에 남길 근거 기사 최대 수
    static final int MAX_EVIDENCE = 10;

    public enum Outcome { CREATED, UPDATED, SKIPPED_EXISTING, SKIPPED_INVALID }

    // 이름이 이미 어디에 있는지: 유행 아이템 / 후보(대기·승인·거절) / 처음
    public enum Known { ITEM, CANDIDATE, NEW }

    private final TrendItemCandidateRepository candidateRepository;
    private final TrendItemRepository itemRepository;
    private final ObjectMapper mapper;

    // Gemini 에 넘길 이름. skip 은 다시 올리지 않을 것(등록된 아이템·거절한 후보), pending 은 대기 중 후보
    public record KnownNames(List<String> skip, List<String> pending) {
    }

    @Transactional(readOnly = true)
    public KnownNames knownNames() {
        List<String> skip = Stream.concat(itemRepository.findAll().stream().map(TrendItem::getName),
                        candidateRepository.findByStatusOrderByMentionCountDescLastSeenOnDescTrendItemCandidateIdDesc(
                                TrendCandidateStatus.REJECTED).stream().map(TrendItemCandidate::getName))
                .distinct().toList();
        List<String> pending = candidateRepository.findByStatusOrderByMentionCountDescLastSeenOnDescTrendItemCandidateIdDesc(
                TrendCandidateStatus.PENDING).stream().map(TrendItemCandidate::getName).toList();
        return new KnownNames(skip, pending);
    }

    /** 이름이 이미 유행 아이템인지, 후보로 있는지, 처음인지 (검색량 점수·이미지 검색이 필요한지 판단용) **/
    @Transactional(readOnly = true)
    public Known known(String name) {
        String normalized = TrendItemCandidate.normalize(name);
        if (existingItemNames().contains(normalized)) {
            return Known.ITEM;
        }
        return candidateRepository.findByNormalizedName(normalized).isPresent() ? Known.CANDIDATE : Known.NEW;
    }

    @Transactional
    public Outcome save(CandidateDraft draft, List<TrendCandidateEvidence> evidence, Optional<Image> image, Double searchScore,
                        LocalDate today) {
        String normalized = TrendItemCandidate.normalize(draft.name());
        if (existingItemNames().contains(normalized)) {
            return Outcome.SKIPPED_EXISTING;
        }
        Optional<TrendItemCandidate> existing = candidateRepository.findByNormalizedName(normalized);
        if (existing.isPresent()) {
            TrendItemCandidate candidate = existing.get();
            List<TrendCandidateEvidence> old = readEvidence(candidate.getEvidence());
            // 같은 날 다시 모아도 이미 저장한 기사는 다시 세지 않는다
            Set<String> oldKeys = old.stream().map(TrendCandidateWriter::key).collect(Collectors.toSet());
            int newMentions = (int) evidence.stream().map(TrendCandidateWriter::key).distinct()
                    .filter(k -> !oldKeys.contains(k)).count();
            candidate.seenAgain(today, newMentions, writeEvidence(merge(old, evidence)));
            candidate.updateSearchScore(searchScore);
            return Outcome.UPDATED;
        }
        TrendItemCategory category;
        try {
            category = TrendItemCategory.valueOf(draft.category().trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return Outcome.SKIPPED_INVALID;
        }
        TrendItemCandidate candidate = TrendItemCandidate.builder()
                .name(draft.name()).nameRomanized(draft.nameRomanized()).category(category)
                .searchKeywords(String.join("|", draft.searchKeywords().stream().limit(20).toList()))
                .description(draft.description()).example(draft.example()).exampleRomanized(draft.exampleRomanized())
                .evidence(writeEvidence(merge(List.of(), evidence))).mentionCount(evidence.size()).seenOn(today)
                .build();
        image.ifPresent(i -> candidate.attachImage(i.url(), i.author(), i.license(), i.pageUrl()));
        candidate.updateSearchScore(searchScore);
        candidateRepository.save(candidate);
        return Outcome.CREATED;
    }

    public List<TrendCandidateEvidence> readEvidence(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return mapper.readValue(json, new TypeReference<List<TrendCandidateEvidence>>() { });
        } catch (Exception e) {
            return List.of();
        }
    }

    private Set<String> existingItemNames() {
        return itemRepository.findAll().stream()
                .map(item -> TrendItemCandidate.normalize(item.getName()))
                .collect(Collectors.toSet());
    }

    // 링크가 같은 근거는 하나로, 최근 것을 앞에 두고 최대 10개
    private static List<TrendCandidateEvidence> merge(List<TrendCandidateEvidence> old, List<TrendCandidateEvidence> fresh) {
        Map<String, TrendCandidateEvidence> byKey = new LinkedHashMap<>();
        for (TrendCandidateEvidence e : fresh) byKey.putIfAbsent(key(e), e);
        for (TrendCandidateEvidence e : old) byKey.putIfAbsent(key(e), e);
        return new ArrayList<>(byKey.values()).subList(0, Math.min(MAX_EVIDENCE, byKey.size()));
    }

    private static String key(TrendCandidateEvidence e) {
        return e.url() == null || e.url().isBlank() ? "title:" + e.title() : e.url();
    }

    private String writeEvidence(List<TrendCandidateEvidence> evidence) {
        try {
            return mapper.writeValueAsString(evidence);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
