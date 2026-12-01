package com.init.kwave.search;

import com.init.kwave.search.dto.SearchResultResponse;
import com.init.kwave.search.repository.SearchQueryRepository;
import com.init.kwave.search.service.SearchService;
import jakarta.persistence.Tuple;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigInteger;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SearchServiceTest {

    @Mock
    private SearchQueryRepository searchQueryRepository;

    @InjectMocks
    private SearchService searchService;

    // 정상적인 검색어 처리

    @Test
    void search_returnsMappedResults() {
        Pageable pageable = PageRequest.of(0, 20);
        Tuple tuple = artistTuple(1, 101, "신화", "신화창조", "shinhwa.jpg");
        when(searchQueryRepository.search(any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(tuple), pageable, 1));

        Page<SearchResultResponse> result = searchService.search("신화", "ko", null, pageable);

        assertThat(result.getTotalElements()).isEqualTo(1);
        SearchResultResponse response = result.getContent().get(0);
        assertThat(response.resultType()).isEqualTo("ARTIST");
        assertThat(response.domainId()).isEqualTo(1);
        assertThat(response.title()).isEqualTo("신화");
    }

    // 검색어 앞뒤 공백 제거

    @Test
    void search_trimsKeyword() {
        Pageable pageable = PageRequest.of(0, 20);
        when(searchQueryRepository.search(any(), any(), any(), any()))
                .thenReturn(Page.<Tuple>empty(pageable));

        searchService.search("   신화   ", "ko", null, pageable);

        ArgumentCaptor<String> keywordCaptor = ArgumentCaptor.forClass(String.class);
        verify(searchQueryRepository).search(keywordCaptor.capture(), any(), any(), any());
        assertThat(keywordCaptor.getValue()).isEqualTo("신화");
    }

    // 빈 검색어 처리

    @Test
    @DisplayName("검색어가 빈 문자열/공백/null 이면 repository 를 호출하지 않고 빈 페이지를 반환한다")
    void search_blankKeyword_returnsEmptyWithoutQuery() {
        Pageable pageable = PageRequest.of(0, 20);

        Page<SearchResultResponse> empty = searchService.search("", "ko", null, pageable);
        Page<SearchResultResponse> blank = searchService.search("   ", "ko", null, pageable);
        Page<SearchResultResponse> nullQuery = searchService.search(null, "ko", null, pageable);

        assertThat(empty.getTotalElements()).isZero();
        assertThat(blank.getTotalElements()).isZero();
        assertThat(nullQuery.getTotalElements()).isZero();
        verifyNoInteractions(searchQueryRepository);
    }

    // type=ARTIST / SONG / VIDEO 검색

    @Test
    @DisplayName("type=ARTIST 는 정규화되어 그대로 repository 에 전달된다")
    void search_typeArtist() {
        assertTypePassedThrough("ARTIST", "ARTIST");
    }

    @Test
    @DisplayName("type=SONG 은 정규화되어 그대로 repository 에 전달된다")
    void search_typeSong() {
        assertTypePassedThrough("SONG", "SONG");
    }

    @Test
    @DisplayName("type=VIDEO 는 정규화되어 그대로 repository 에 전달된다")
    void search_typeVideo() {
        assertTypePassedThrough("VIDEO", "VIDEO");
    }

    // 음식은 type=FOOD 로 지정했을 때 검색한다
    @Test
    void search_typeFood() {
        assertTypePassedThrough("FOOD", "FOOD");
    }

    // 챗봇용 검색은 전체 검색에서 음식을 뺀 쿼리를 쓴다
    @Test
    void searchExcludingFood_asksRepositoryWithoutFood() {
        Pageable pageable = PageRequest.of(0, 4);
        when(searchQueryRepository.search(any(), any(), any(), any(), eq(false)))
                .thenReturn(Page.<Tuple>empty(pageable));

        searchService.searchExcludingFood("김치", "en", null, pageable);

        verify(searchQueryRepository).search(eq("김치"), eq("en"), isNull(), eq(pageable), eq(false));
    }

    // 소문자 food 도 FOOD 로 바꿔 검색한다
    @Test
    void search_typeFoodLowercaseNormalized() {
        assertTypePassedThrough("food", "FOOD");
    }

    // 음식 결과는 resultType FOOD, 음식 ID 를 domainId·contentId 로, 분류 이름을 부제목으로 돌려준다
    @Test
    void search_mapsFoodTuple() {
        Pageable pageable = PageRequest.of(0, 20);
        Tuple tuple = mock(Tuple.class);
        when(tuple.get("result_type", String.class)).thenReturn("FOOD");
        when(tuple.get("subtype", String.class)).thenReturn("RICE");
        when(tuple.get("domain_id")).thenReturn(17301);
        when(tuple.get("content_id")).thenReturn(17301);
        when(tuple.get("title", String.class)).thenReturn("Bibimbap");
        when(tuple.get("subtitle", String.class)).thenReturn("Rice");
        when(tuple.get("image_url", String.class)).thenReturn("https://upload.wikimedia.org/bibimbap.jpg");
        when(searchQueryRepository.search(any(), any(), eq("FOOD"), any()))
                .thenReturn(new PageImpl<>(List.of(tuple), pageable, 1));

        SearchResultResponse response = searchService.search("비빔밥", "en", "FOOD", pageable).getContent().get(0);

        assertThat(response.resultType()).isEqualTo("FOOD");
        assertThat(response.domainId()).isEqualTo(17301);
        assertThat(response.contentId()).isEqualTo(17301);
        assertThat(response.title()).isEqualTo("Bibimbap");
        assertThat(response.subtitle()).isEqualTo("Rice");
        assertThat(response.thumbnailUrl()).isEqualTo("https://upload.wikimedia.org/bibimbap.jpg");
    }

    @Test
    @DisplayName("type 은 대소문자를 구분하지 않고 대문자로 정규화된다 (artist -> ARTIST)")
    void search_typeLowercaseNormalized() {
        assertTypePassedThrough("artist", "ARTIST");
    }

    // 잘못된 type 입력 처리

    @Test
    @DisplayName("허용되지 않은 type(MOVIE 등)은 null(전체 검색)로 처리된다")
    void search_invalidType_treatedAsNull() {
        assertTypePassedThrough("MOVIE", null);
    }

    @Test
    @DisplayName("빈 type 은 null(전체 검색)로 처리된다")
    void search_blankType_treatedAsNull() {
        assertTypePassedThrough("", null);
    }

    // lang 값 처리
    // (verify 는 목의 호출을 누적 카운트하므로, 각 케이스를 개별 테스트로 분리한다)

    @Test
    @DisplayName("lang 이 주어지면 그대로 repository 에 전달된다")
    void search_langProvided() {
        assertLangPassedThrough("en", "en");
    }

    @Test
    @DisplayName("lang 이 null 이면 기본값 ko 로 repository 에 전달된다")
    void search_langDefaultsWhenNull() {
        assertLangPassedThrough(null, "ko");
    }

    @Test
    @DisplayName("lang 이 공백이면 기본값 ko 로 repository 에 전달된다")
    void search_langDefaultsWhenBlank() {
        assertLangPassedThrough("   ", "ko");
    }

    // 검색 결과가 없을 때 처리

    @Test
    @DisplayName("repository 결과가 비어 있으면 빈 페이지를 그대로 반환한다")
    void search_noResults_returnsEmptyPage() {
        Pageable pageable = PageRequest.of(0, 20);
        when(searchQueryRepository.search(any(), any(), any(), any()))
                .thenReturn(Page.<Tuple>empty(pageable));

        Page<SearchResultResponse> result = searchService.search("존재하지않는검색어", "ko", null, pageable);

        assertThat(result.getContent()).isEmpty();
        assertThat(result.getTotalElements()).isZero();
    }

    // Tuple -> SearchResultResponse 변환

    @Test
    @DisplayName("Tuple 의 각 컬럼이 SearchResultResponse 필드로 올바르게 매핑되고, 숫자 컬럼은 Integer 로 변환된다")
    void search_mapsTupleToResponse() {
        Pageable pageable = PageRequest.of(0, 20);
        Tuple tuple = mock(Tuple.class);
        when(tuple.get("result_type", String.class)).thenReturn("VIDEO");
        when(tuple.get("subtype", String.class)).thenReturn("MOVIE");
        // 네이티브 쿼리의 숫자 컬럼은 드라이버에 따라 Long/BigInteger 등으로 올 수 있음을 모사한다
        when(tuple.get("domain_id")).thenReturn(496243L);
        when(tuple.get("content_id")).thenReturn(BigInteger.valueOf(496243));
        when(tuple.get("title", String.class)).thenReturn("기생충");
        when(tuple.get("subtitle", String.class)).thenReturn("코미디, 스릴러, 드라마");
        when(tuple.get("image_url", String.class)).thenReturn("poster.jpg");
        when(searchQueryRepository.search(any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(tuple), pageable, 1));

        SearchResultResponse response = searchService.search("기생충", "ko", "VIDEO", pageable)
                .getContent().get(0);

        assertThat(response.resultType()).isEqualTo("VIDEO");
        assertThat(response.subtype()).isEqualTo("MOVIE");
        assertThat(response.domainId()).isEqualTo(496243);
        assertThat(response.contentId()).isEqualTo(496243);
        assertThat(response.title()).isEqualTo("기생충");
        assertThat(response.subtitle()).isEqualTo("코미디, 스릴러, 드라마");
        assertThat(response.imageUrl()).isEqualTo("poster.jpg");
    }

    @Test
    @DisplayName("subtype 등 null 컬럼은 null 로 매핑된다")
    void search_mapsNullColumns() {
        Pageable pageable = PageRequest.of(0, 20);
        Tuple tuple = artistTuple(7, 700, "god", null, null); // 아티스트는 subtype/이미지가 없을 수 있음
        when(searchQueryRepository.search(any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(tuple), pageable, 1));

        SearchResultResponse response = searchService.search("god", "ko", "ARTIST", pageable)
                .getContent().get(0);

        assertThat(response.subtype()).isNull();
        assertThat(response.subtitle()).isNull();
        assertThat(response.imageUrl()).isNull();
    }

    // 페이징 결과 처리

    @Test
    @DisplayName("repository 의 페이지 메타데이터(페이지 번호/크기/전체 개수)를 그대로 유지한다")
    void search_preservesPaging() {
        Pageable pageable = PageRequest.of(1, 5);
        Tuple tuple = artistTuple(2, 200, "핑클", "핑클", "fin.jpg");
        when(searchQueryRepository.search(any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(tuple), pageable, 53));

        Page<SearchResultResponse> result = searchService.search("사랑", "ko", null, pageable);

        assertThat(result.getNumber()).isEqualTo(1);
        assertThat(result.getSize()).isEqualTo(5);
        assertThat(result.getTotalElements()).isEqualTo(53);
        assertThat(result.getContent()).hasSize(1);
    }

    // 헬퍼

    // type 이 정규화되어 repository 로 전달되는지 검증한다 (기대값이 null 이면 isNull 로 검증)
    private void assertTypePassedThrough(String inputType, String expectedType) {
        Pageable pageable = PageRequest.of(0, 20);
        when(searchQueryRepository.search(any(), any(), any(), any()))
                .thenReturn(Page.<Tuple>empty(pageable));

        searchService.search("신화", "ko", inputType, pageable);

        if (expectedType == null) {
            verify(searchQueryRepository).search(any(), any(), isNull(), any());
        } else {
            verify(searchQueryRepository).search(any(), any(), eq(expectedType), any());
        }
    }

    // lang 이 정규화되어 repository 로 전달되는지 검증한다
    private void assertLangPassedThrough(String inputLang, String expectedLang) {
        Pageable pageable = PageRequest.of(0, 20);
        when(searchQueryRepository.search(any(), any(), any(), any()))
                .thenReturn(Page.<Tuple>empty(pageable));

        searchService.search("신화", inputLang, null, pageable);

        verify(searchQueryRepository).search(any(), eq(expectedLang), any(), any());
    }

    private Tuple artistTuple(Integer domainId, Integer contentId, String title, String subtitle, String imageUrl) {
        Tuple tuple = mock(Tuple.class);
        when(tuple.get("result_type", String.class)).thenReturn("ARTIST");
        when(tuple.get("subtype", String.class)).thenReturn(null);
        when(tuple.get("domain_id")).thenReturn(domainId);
        when(tuple.get("content_id")).thenReturn(contentId);
        when(tuple.get("title", String.class)).thenReturn(title);
        when(tuple.get("subtitle", String.class)).thenReturn(subtitle);
        when(tuple.get("image_url", String.class)).thenReturn(imageUrl);
        return tuple;
    }
}
