package com.init.kwave.search.service;

import com.init.kwave.common.util.ImageUrls;
import com.init.kwave.search.dto.SearchResultResponse;
import com.init.kwave.search.repository.SearchQueryRepository;
import jakarta.persistence.Tuple;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SearchService {

    private static final Set<String> ALLOWED_TYPES = Set.of("ARTIST", "SONG", "VIDEO", "FOOD");
    private static final String DEFAULT_LANG = "ko";

    private final SearchQueryRepository searchQueryRepository;

    // 아티스트/노래/영상 통합 검색. q 는 저장된 모든 번역 제목을 대상으로 검색하고,
    // lang 은 응답에 어떤 언어의 제목을 보여줄지만 결정한다 (요청 언어 -> ko -> 원본 컬럼 순으로 폴백).
    public Page<SearchResultResponse> search(String q, String lang, String type, Pageable pageable) {
        return search(q, lang, type, pageable, true);
    }

    // 챗봇용: 음식 질문은 따로 처리하므로 전체 검색에서 음식을 빼고 찾는다
    public Page<SearchResultResponse> searchExcludingFood(String q, String lang, String type, Pageable pageable) {
        return search(q, lang, type, pageable, false);
    }

    private Page<SearchResultResponse> search(String q, String lang, String type, Pageable pageable, boolean includeFood) {
        if (q == null || q.isBlank()) {
            return Page.empty(pageable);
        }

        String keyword = q.trim();
        String language = lang == null || lang.isBlank() ? DEFAULT_LANG : lang;
        String normalizedType = normalizeType(type);

        log.debug("통합 검색 요청: q={}, lang={}, type={}", keyword, language, normalizedType);

        Page<Tuple> page = includeFood
                ? searchQueryRepository.search(keyword, language, normalizedType, pageable)
                : searchQueryRepository.search(keyword, language, normalizedType, pageable, false);
        return page.map(this::toResponse);
    }

    // 허용되지 않은 type 값은 무시하고 전체 검색으로 처리한다
    private String normalizeType(String type) {
        if (type == null || type.isBlank()) {
            return null;
        }
        String upper = type.trim().toUpperCase();
        return ALLOWED_TYPES.contains(upper) ? upper : null;
    }

    private SearchResultResponse toResponse(Tuple tuple) {
        return new SearchResultResponse(
                tuple.get("result_type", String.class),
                tuple.get("subtype", String.class),
                asInteger(tuple.get("domain_id")),
                asInteger(tuple.get("content_id")),
                tuple.get("title", String.class),
                tuple.get("subtitle", String.class),
                tuple.get("image_url", String.class),
                ImageUrls.posterThumb(tuple.get("image_url", String.class))
        );
    }

    // 네이티브 쿼리 결과의 숫자 컬럼은 JDBC 드라이버에 따라 Integer/BigInteger/Long 등으로 달라질 수 있어 안전하게 변환한다
    private Integer asInteger(Object value) {
        return value == null ? null : ((Number) value).intValue();
    }
}
