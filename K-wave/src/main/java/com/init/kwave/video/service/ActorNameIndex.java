package com.init.kwave.video.service;

import com.init.kwave.video.repository.ActorRepository;
import com.init.kwave.video.repository.ActorTranslationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// 배우 이름(한국어 + en·ja·zh 번역)을 정규화해 메모리에 올려 두고 이름으로 배우 번호를 찾는다.
// 배우·번역 CSV 를 다시 적재해도 TTL 이 지나면 다음 조회 때 새로 불러온다
@Component
@RequiredArgsConstructor
public class ActorNameIndex {

    static final long TTL_MILLIS = 10 * 60 * 1000L;
    // 부분 일치가 너무 많이 잡혀도 이만큼만 돌려준다
    static final int MAX_CONTAINING = 200;
    static final int MIN_CONTAINING_LENGTH = 2;

    private final ActorRepository actorRepository;
    private final ActorTranslationRepository actorTranslationRepository;

    private volatile Snapshot snapshot;

    // 정규화한 이름이 정확히 같은 배우 번호를 찾는다. 없으면 (2글자 이상일 때) 이름에 질의가 들어 있는 배우 번호
    public Set<Integer> search(String name) {
        String query = ActorNameNormalizer.normalize(name);
        if (query.isEmpty()) {
            return Set.of();
        }
        Snapshot current = current();
        List<Integer> exact = current.exact().get(query);
        if (exact != null) {
            return new LinkedHashSet<>(exact);
        }
        if (query.length() < MIN_CONTAINING_LENGTH) {
            return Set.of();
        }
        return containing(current, query);
    }

    private Set<Integer> containing(Snapshot current, String query) {
        Set<Integer> found = new LinkedHashSet<>();
        for (Entry entry : current.entries()) {
            if (found.size() >= MAX_CONTAINING) {
                break;
            }
            if (entry.normalized().contains(query)) {
                found.add(entry.actorId());
            }
        }
        return found;
    }

    private Snapshot current() {
        Snapshot loaded = snapshot;
        if (loaded != null && !isExpired(loaded)) {
            return loaded;
        }
        synchronized (this) {
            if (snapshot == null || isExpired(snapshot)) {
                snapshot = load();
            }
            return snapshot;
        }
    }

    private boolean isExpired(Snapshot loaded) {
        return System.currentTimeMillis() - loaded.loadedAt() > TTL_MILLIS;
    }

    // 배우 원문 이름과 번역 이름을 전부 읽어 정규화 색인을 만든다
    private Snapshot load() {
        List<Entry> entries = new ArrayList<>();
        actorRepository.findAll().forEach(actor -> addEntry(entries, actor.getActorId(), actor.getName()));
        actorTranslationRepository.findAll()
                .forEach(translation -> addEntry(entries, translation.getActorId(), translation.getName()));

        Map<String, List<Integer>> exact = new LinkedHashMap<>();
        entries.forEach(entry -> exact.computeIfAbsent(entry.normalized(), key -> new ArrayList<>()).add(entry.actorId()));
        return new Snapshot(exact, List.copyOf(entries), System.currentTimeMillis());
    }

    private void addEntry(List<Entry> entries, Integer actorId, String name) {
        String normalized = ActorNameNormalizer.normalize(name);
        if (!normalized.isEmpty()) {
            entries.add(new Entry(normalized, actorId));
        }
    }

    private record Entry(String normalized, Integer actorId) {
    }

    private record Snapshot(Map<String, List<Integer>> exact, List<Entry> entries, long loadedAt) {
    }
}
