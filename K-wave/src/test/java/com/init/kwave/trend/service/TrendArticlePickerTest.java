package com.init.kwave.trend.service;

import com.init.kwave.trend.client.ArticlePageClient;
import com.init.kwave.trend.client.GeminiTrendClient;
import com.init.kwave.trend.client.GeminiTrendClient.ArticleInput;
import com.init.kwave.trend.client.GeminiTrendClient.ArticleJudgment;
import com.init.kwave.trend.client.NaverNewsClient;
import com.init.kwave.trend.client.TrendSignal;
import com.init.kwave.trend.dto.TrendCandidateEvidence;
import com.init.kwave.trend.entity.TrendDescriptionVerdict;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 대표 기사 고르기: 후보 기사 모으기, 제목 거르기, 지금 링크 우선, 판단 실패 처리 (#131)
class TrendArticlePickerTest {

    private final NaverNewsClient naver = mock(NaverNewsClient.class);
    private final ArticlePageClient pages = mock(ArticlePageClient.class);
    private final GeminiTrendClient gemini = mock(GeminiTrendClient.class);
    private final TrendArticlePicker picker = new TrendArticlePicker(naver, pages, gemini);

    @BeforeEach
    void setUp() {
        when(gemini.isEnabled()).thenReturn(true);
        when(naver.isEnabled()).thenReturn(true);
        when(naver.relevant(anyString(), anyInt())).thenReturn(List.of());
        when(pages.read(anyString())).thenReturn(Optional.empty());
    }

    @Test
    void 제목_비교는_공백_따옴표_대소문자를_무시하고_한_글자_검색어는_쓰지_않는다() {
        List<String> keys = TrendArticlePicker.keys("스타벅스 헬로키티", List.of("헬로키티", "키"));

        assertThat(keys).containsExactly("스타벅스헬로키티", "헬로키티");
        assertThat(TrendArticlePicker.titleMatches("스타벅스 '헬로 키티' 굿즈에 오픈런", keys)).isTrue();
        assertThat(TrendArticlePicker.titleMatches("신동우 스타벅스 대표 \"4분기 흑자\"", keys)).isFalse();
        assertThat(TrendArticlePicker.titleMatches("KATSEYE 헤드라이너", TrendArticlePicker.keys("katseye", List.of()))).isTrue();
    }

    @Test
    void 제목에_이름이_나오는_기사만_Gemini_에_넘기고_없으면_부르지_않고_못_찾음이다() {
        when(naver.relevant(eq("말랑이"), anyInt())).thenReturn(List.of(
                news("두쫀쿠 이어 한정선까지 1020 열광", "https://news/hanjung")));

        TrendArticlePicker.Result result = picker.pick(request("말랑이", null, List.of()));

        assertThat(result.status()).isEqualTo(TrendArticlePicker.Status.NOT_FOUND);
        verify(gemini, never()).judgeArticles(anyString(), anyString(), anyList(), anyString(), anyList(), any());
    }

    @Test
    void 지금_링크를_맨_앞에_두고_통과하면_그대로_유지한다() {
        when(pages.read("https://news/current")).thenReturn(Optional.of(new ArticlePageClient.Page("두쫀쿠 오픈런 열풍", "첫 문단")));
        when(naver.relevant(eq("두쫀쿠"), anyInt())).thenReturn(List.of(news("두쫀쿠 가격 비교", "https://news/other")));
        when(gemini.judgeArticles(anyString(), anyString(), anyList(), anyString(), anyList(), eq(0)))
                .thenReturn(new ArticleJudgment(Set.of(0, 1), 0, "주제 기사", TrendDescriptionVerdict.SUPPORTED, List.of()));

        TrendArticlePicker.Result result = picker.pick(request("두쫀쿠", "https://news/current", List.of()));

        assertThat(result.found()).isTrue();
        assertThat(result.keptCurrent()).isTrue();
        assertThat(result.url()).isEqualTo("https://news/current");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ArticleInput>> inputs = ArgumentCaptor.forClass(List.class);
        verify(gemini).judgeArticles(eq("두쫀쿠"), eq("FOOD"), anyList(), eq("설명"), inputs.capture(), eq(0));
        assertThat(inputs.getValue()).extracting(ArticleInput::title).containsExactly("두쫀쿠 오픈런 열풍", "두쫀쿠 가격 비교");
        assertThat(inputs.getValue().get(0).lead()).isEqualTo("첫 문단");
    }

    @Test
    void 지금_링크가_탈락하면_고른_다른_기사로_바꾸고_근거_기사도_후보가_된다() {
        List<TrendCandidateEvidence> evidence = List.of(
                new TrendCandidateEvidence("NAVER_NEWS", "스타벅스 헬로키티 굿즈 오픈런", "https://news/yna"));
        when(pages.read("https://news/ceo")).thenReturn(Optional.of(new ArticlePageClient.Page("스타벅스 헬로키티 효과 실적", null)));
        when(gemini.judgeArticles(anyString(), anyString(), anyList(), anyString(), anyList(), eq(0)))
                .thenReturn(new ArticleJudgment(Set.of(1), 1, "오픈런을 다룬 기사", TrendDescriptionVerdict.PARTIAL, List.of("미니 트리")));

        TrendArticlePicker.Result result = picker.pick(new TrendArticlePicker.Request("스타벅스 헬로키티", "ITEM",
                List.of("헬로키티"), "설명", "https://news/ceo", evidence));

        assertThat(result.found()).isTrue();
        assertThat(result.keptCurrent()).isFalse();
        assertThat(result.url()).isEqualTo("https://news/yna");
        assertThat(result.verdict()).isEqualTo(TrendDescriptionVerdict.PARTIAL);
        assertThat(result.unsupportedClaims()).containsExactly("미니 트리");
    }

    @Test
    void 키가_없거나_Gemini_호출이_실패하면_판단_못_함이라_아무것도_바꾸지_않게_한다() {
        when(naver.relevant(eq("두쫀쿠"), anyInt())).thenReturn(List.of(news("두쫀쿠 열풍", "https://news/a")));
        when(gemini.judgeArticles(anyString(), anyString(), anyList(), anyString(), anyList(), isNull()))
                .thenThrow(new IllegalStateException("429"));

        assertThat(picker.pick(request("두쫀쿠", null, List.of())).unavailable()).isTrue();

        when(gemini.isEnabled()).thenReturn(false);
        assertThat(picker.pick(request("두쫀쿠", null, List.of())).unavailable()).isTrue();
    }

    @Test
    void 검색어는_이름과_다른_키워드까지_최대_세_개만_검색한다() {
        picker.pick(request("캣츠아이", null, List.of("캣츠아이", "KATSEYE", "하이브 걸그룹", "LA")));

        verify(naver).relevant(eq("캣츠아이"), anyInt());
        verify(naver).relevant(eq("KATSEYE"), anyInt());
        verify(naver).relevant(eq("하이브 걸그룹"), anyInt());
        verify(naver, never()).relevant(eq("LA"), anyInt());
    }

    private static TrendArticlePicker.Request request(String name, String currentUrl, List<String> keywords) {
        return new TrendArticlePicker.Request(name, "FOOD", keywords, "설명", currentUrl, List.of());
    }

    private static TrendSignal news(String title, String url) {
        return new TrendSignal(TrendSignal.NAVER_NEWS, "q", title, "요약", url);
    }
}
