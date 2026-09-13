package com.init.kwave.content.service;

import com.init.kwave.content.dto.RelationDerivationResult;
import com.init.kwave.content.entity.ContentRelation;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.video.entity.VideoActor;
import com.init.kwave.video.repository.VideoActorRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class ContentRelationService {

    private static final String CO_STAR = "CO_STAR";

    private final VideoActorRepository videoActorRepository;
    private final ContentRelationRepository contentRelationRepository;

    // 같은 배우가 출연한 영상 쌍을 CO_STAR 관계로 적재한다 (재실행해도 중복 생성하지 않는다)
    @Transactional
    public RelationDerivationResult deriveCoStarRelations() {
        List<VideoActor> links = videoActorRepository.findAll();
        Map<Integer, List<Integer>> videosByActor = groupVideosByActor(links);

        Set<Long> derivedPairs = derivePairs(videosByActor);
        Set<Long> existingPairs = loadExistingCoStarPairs();

        List<ContentRelation> toCreate = derivedPairs.stream()
                .filter(pair -> !existingPairs.contains(pair))
                .map(this::toRelation)
                .toList();

        contentRelationRepository.saveAll(toCreate);
        log.info("CO_STAR 적재 완료: 도출 {}쌍, 신규 {}, 기존 스킵 {}",
                derivedPairs.size(), toCreate.size(), derivedPairs.size() - toCreate.size());

        return new RelationDerivationResult(
                links.size(),
                videosByActor.size(),
                derivedPairs.size(),
                toCreate.size(),
                derivedPairs.size() - toCreate.size()
        );
    }

    // 배우별 출연 영상 contentId 목록으로 묶는다
    private Map<Integer, List<Integer>> groupVideosByActor(List<VideoActor> links) {
        Map<Integer, List<Integer>> map = new HashMap<>();
        for (VideoActor link : links) {
            map.computeIfAbsent(link.getActorId(), key -> new ArrayList<>())
                    .add(link.getContentId());
        }
        return map;
    }

    // 배우별 영상 목록에서 정규화된(source<target) 쌍 키를 모두 만든다
    private Set<Long> derivePairs(Map<Integer, List<Integer>> videosByActor) {
        Set<Long> pairs = new HashSet<>();
        for (List<Integer> videos : videosByActor.values()) {
            addPairs(pairs, videos);
        }
        return pairs;
    }

    // 한 배우의 출연 영상 목록에서 가능한 모든 쌍을 집합에 넣는다
    private void addPairs(Set<Long> pairs, List<Integer> videos) {
        for (int i = 0; i < videos.size(); i++) {
            for (int j = i + 1; j < videos.size(); j++) {
                int a = videos.get(i);
                int b = videos.get(j);
                if (a != b) {
                    pairs.add(encodePair(Math.min(a, b), Math.max(a, b)));
                }
            }
        }
    }

    // 이미 적재된 CO_STAR 쌍을 정규화 키 집합으로 읽어 재적재 중복을 막는다
    private Set<Long> loadExistingCoStarPairs() {
        Set<Long> pairs = new HashSet<>();
        for (ContentRelation relation : contentRelationRepository.findByRelationType(CO_STAR)) {
            int source = Math.min(relation.getSourceContentId(), relation.getTargetContentId());
            int target = Math.max(relation.getSourceContentId(), relation.getTargetContentId());
            pairs.add(encodePair(source, target));
        }
        return pairs;
    }

    // 두 contentId 를 하나의 long 키로 인코딩한다 (상위 32비트 source, 하위 32비트 target)
    private long encodePair(int source, int target) {
        return ((long) source << 32) | (target & 0xFFFFFFFFL);
    }

    // pair 키를 CO_STAR 연관관계 엔티티로 되돌린다
    private ContentRelation toRelation(long pair) {
        int source = (int) (pair >> 32);
        int target = (int) (pair & 0xFFFFFFFFL);
        return ContentRelation.builder()
                .sourceContentId(source)
                .targetContentId(target)
                .relationType(CO_STAR)
                .build();
    }
}
