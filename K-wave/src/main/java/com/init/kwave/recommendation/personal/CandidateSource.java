package com.init.kwave.recommendation.personal;

import com.init.kwave.recommendation.dto.PersonalRecommendationResponse;
import com.init.kwave.recommendation.personal.RecommendationComposer.RecommendedItem;
import com.init.kwave.recommendation.personal.RecommendationWeights.DomainWeights;

import java.util.List;

// 도메인별 추천 재료. 장르를 어디서 읽고 점수에 무엇을 넣는지만 도메인마다 다르다
public interface CandidateSource {

    boolean supports(RecommendationType type);

    // 해당 타입 전체를 후보로 읽는다 (찜한 것도 포함, 취향 계산에 그 장르를 쓴다)
    List<RecommendationCandidate> loadCandidates(RecommendationType type);

    DomainWeights weights();

    // 같은 묶음(곡의 가수) 연속 배치를 막을지
    default boolean spreadsGroups() {
        return false;
    }

    // 추천 결과를 응답 카드로 바꾼다 (입력 순서 유지)
    List<PersonalRecommendationResponse> toResponses(List<RecommendedItem> items, RecommendationType type, String language);
}
