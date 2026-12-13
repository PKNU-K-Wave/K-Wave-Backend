package com.init.kwave.chat.agent.tool;

import com.init.kwave.video.entity.FamousLine;
import com.init.kwave.video.entity.FamousLineTranslation;
import com.init.kwave.video.repository.FamousLineRepository;
import com.init.kwave.video.repository.FamousLineTranslationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 명대사로 작품 찾기. 명대사는 한국어 원문 + en·ja·zh 번역 (2026-12 기준 260줄 × 4)이라 처음 쓸 때 메모리에 올린다.
 * 사용자는 대사를 조금 다르게 적으므로 글자 두 개씩 묶은 조각이 얼마나 겹치는지로 비교한다 (모든 언어에 같은 방식).
 */
@Component
@RequiredArgsConstructor
class FamousLineIndex {

    static final double MIN_SCORE = 0.4;
    static final double CLOSE_GAP = 0.3;

    private final FamousLineRepository lines;
    private final FamousLineTranslationRepository translations;
    private volatile List<Entry> entries;

    record Match(Integer contentId, Integer lineId, double score) {
    }

    private record Entry(Integer contentId, Integer lineId, Set<String> grams) {
    }

    /** 비슷한 명대사가 있는 작품을 점수 순으로 (작품마다 한 번) */
    List<Match> search(String quote, int limit) {
        Set<String> query = grams(quote);
        if (query.size() < 3) {
            return List.of();
        }
        Map<Integer, Match> best = new LinkedHashMap<>();
        for (Entry entry : entries()) {
            long shared = query.stream().filter(entry.grams()::contains).count();
            double score = (double) shared / query.size();
            if (score >= MIN_SCORE) {
                best.merge(entry.contentId(), new Match(entry.contentId(), entry.lineId(), score),
                        (a, b) -> a.score() >= b.score() ? a : b);
            }
        }
        List<Match> sorted = best.values().stream().sorted(Comparator.comparingDouble(Match::score).reversed()).toList();
        if (sorted.isEmpty()) {
            return sorted;
        }
        // 거의 같은 대사가 있으면 조금만 겹치는 다른 작품은 빼서 모델이 헷갈리지 않게 한다
        double floor = sorted.get(0).score() - CLOSE_GAP;
        return sorted.stream().filter(m -> m.score() >= floor).limit(limit).toList();
    }

    private List<Entry> entries() {
        List<Entry> loaded = entries;
        if (loaded == null) {
            synchronized (this) {
                if (entries == null) {
                    List<Entry> all = new ArrayList<>();
                    Map<Integer, Integer> contentOf = new LinkedHashMap<>();
                    for (FamousLine line : lines.findAll()) {
                        contentOf.put(line.getLineId(), line.getContentId());
                        all.add(new Entry(line.getContentId(), line.getLineId(), grams(line.getLineText())));
                    }
                    for (FamousLineTranslation t : translations.findAll()) {
                        Integer contentId = contentOf.get(t.getLineId());
                        if (contentId != null) {
                            all.add(new Entry(contentId, t.getLineId(), grams(t.getLineText())));
                        }
                    }
                    entries = List.copyOf(all);
                }
                loaded = entries;
            }
        }
        return loaded;
    }

    static Set<String> grams(String text) {
        String normalized = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
        Set<String> grams = new HashSet<>();
        for (int i = 0; i + 1 < normalized.length(); i++) {
            grams.add(normalized.substring(i, i + 2));
        }
        return grams;
    }
}
