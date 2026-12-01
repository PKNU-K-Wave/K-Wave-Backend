package com.init.kwave.trend.service;

import com.init.kwave.trend.client.ArticlePageClient;
import com.init.kwave.trend.client.GeminiQuotaExceededException;
import com.init.kwave.trend.client.GeminiTrendClient;
import com.init.kwave.trend.client.GeminiTrendClient.ArticleInput;
import com.init.kwave.trend.client.GeminiTrendClient.ArticleJudgment;
import com.init.kwave.trend.client.GeminiTrendClient.JudgeEntry;
import com.init.kwave.trend.client.NaverNewsClient;
import com.init.kwave.trend.client.TrendSignal;
import com.init.kwave.trend.dto.TrendCandidateEvidence;
import com.init.kwave.trend.entity.TrendDescriptionVerdict;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 대표 기사 고르기: 후보 기사 모으기, 이름 거르기, 지금 링크 우선, 여러 아이템 묶어 판단, 한도 초과·실패 처리 (#131)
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
    void 이름_비교는_공백_따옴표_대소문자를_무시하고_한_글자_검색어는_쓰지_않는다() {
        List<String> keys = TrendArticlePicker.keys("스타벅스 헬로키티", List.of("헬로키티", "키"));

        assertThat(keys).containsExactly("스타벅스헬로키티", "헬로키티");
        assertThat(TrendArticlePicker.titleMatches("스타벅스 '헬로 키티' 굿즈에 오픈런", keys)).isTrue();
        assertThat(TrendArticlePicker.titleMatches("신동우 스타벅스 대표 \"4분기 흑자\"", keys)).isFalse();
        assertThat(TrendArticlePicker.titleMatches("KATSEYE 헤드라이너", TrendArticlePicker.keys("katseye", List.of()))).isTrue();
    }

    @Test
    void 이름이_나오는_기사가_없으면_Gemini_를_부르지_않고_못_찾음이다() {
        when(naver.relevant(eq("말랑이"), anyInt())).thenReturn(List.of(
                news("두쫀쿠 이어 한정선까지 1020 열광", "https://news/hanjung")));

        TrendArticlePicker.Result result = picker.pick(request("말랑이", null, List.of()));

        assertThat(result.status()).isEqualTo(TrendArticlePicker.Status.NOT_FOUND);
        verify(gemini, never()).judgeArticles(anyList());
    }

    @Test
    void 지금_링크를_맨_앞에_두고_통과하면_그대로_유지한다() {
        when(pages.read("https://news/current")).thenReturn(Optional.of(new ArticlePageClient.Page("두쫀쿠 오픈런 열풍", "첫 문단")));
        when(naver.relevant(eq("두쫀쿠"), anyInt())).thenReturn(List.of(news("두쫀쿠 가격 비교", "https://news/other")));
        when(gemini.judgeArticles(anyList())).thenReturn(Map.of("0", judgment(0, TrendDescriptionVerdict.SUPPORTED)));

        TrendArticlePicker.Result result = picker.pick(request("두쫀쿠", "https://news/current", List.of()));

        assertThat(result.found()).isTrue();
        assertThat(result.keptCurrent()).isTrue();
        assertThat(result.url()).isEqualTo("https://news/current");
        JudgeEntry entry = captureEntries(1).get(0);
        assertThat(entry.preferredId()).isZero();
        assertThat(entry.articles()).extracting(ArticleInput::title).containsExactly("두쫀쿠 오픈런 열풍", "두쫀쿠 가격 비교");
        assertThat(entry.articles().get(0).lead()).isEqualTo("첫 문단");
    }

    @Test
    void 지금_링크가_탈락하면_고른_다른_기사로_바꾸고_근거_기사도_후보가_된다() {
        List<TrendCandidateEvidence> evidence = List.of(
                new TrendCandidateEvidence("NAVER_NEWS", "스타벅스 헬로키티 굿즈 오픈런", "https://news/yna"));
        when(pages.read("https://news/ceo")).thenReturn(Optional.of(new ArticlePageClient.Page("스타벅스 헬로키티 효과 실적", null)));
        when(gemini.judgeArticles(anyList())).thenReturn(Map.of("0", new ArticleJudgment(Set.of(1), 1, "오픈런을 다룬 기사",
                TrendDescriptionVerdict.PARTIAL, List.of("미니 트리"))));

        TrendArticlePicker.Result result = picker.pick(new TrendArticlePicker.Request("스타벅스 헬로키티", "ITEM",
                List.of("헬로키티"), "설명", "https://news/ceo", evidence));

        assertThat(result.keptCurrent()).isFalse();
        assertThat(result.url()).isEqualTo("https://news/yna");
        assertThat(result.verdict()).isEqualTo(TrendDescriptionVerdict.PARTIAL);
        assertThat(result.unsupportedClaims()).containsExactly("미니 트리");
    }

    @Test
    void 지금_링크는_이름이_안_나와도_항상_판단에_넣고_이름은_요약에_나와도_통과한다() {
        // 영문 기사라 한글 이름이 없는 지금 링크
        when(pages.read("https://news/en")).thenReturn(Optional.of(new ArticlePageClient.Page("How Dujjonku became a craze", null)));
        when(naver.relevant(eq("두쫀쿠"), anyInt())).thenReturn(List.of(
                new TrendSignal(TrendSignal.NAVER_NEWS, "q", "디저트 오픈런 이유", "두쫀쿠 다음은 머랭롤", "https://news/summary"),
                news("편의점 신상 디저트", "https://news/none")));
        when(gemini.judgeArticles(anyList())).thenReturn(Map.of("0", judgment(0, TrendDescriptionVerdict.SUPPORTED)));

        assertThat(picker.pick(request("두쫀쿠", "https://news/en", List.of())).keptCurrent()).isTrue();
        // 요약에만 이름이 나온 기사는 넘기고, 어디에도 이름이 없는 기사는 뺀다
        assertThat(captureEntries(1).get(0).articles()).extracting(ArticleInput::title)
                .containsExactly("How Dujjonku became a craze", "디저트 오픈런 이유");
    }

    @Test
    void 여러_아이템은_8개씩_묶어_한_번에_묻고_결과는_입력_순서대로_돌려준다() {
        List<TrendArticlePicker.Request> requests = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            String name = "아이템" + i;
            when(naver.relevant(eq(name), anyInt())).thenReturn(List.of(news(name + " 오픈런", "https://news/" + i)));
            requests.add(request(name, null, List.of()));
        }
        when(gemini.judgeArticles(anyList())).thenAnswer(inv -> {
            List<JudgeEntry> entries = inv.getArgument(0);
            Map<String, ArticleJudgment> map = new java.util.HashMap<>();
            entries.forEach(e -> map.put(e.key(), judgment(0, TrendDescriptionVerdict.SUPPORTED)));
            return map;
        });

        List<TrendArticlePicker.Result> results = picker.pickAll(requests);

        assertThat(results).extracting(TrendArticlePicker.Result::url)
                .containsExactly("https://news/0", "https://news/1", "https://news/2", "https://news/3", "https://news/4",
                        "https://news/5", "https://news/6", "https://news/7", "https://news/8");
        assertThat(captureEntries(2)).hasSize(1);
    }

    @Test
    void 하루_한도를_넘으면_다시_시도하지_않고_판단_못_함으로_남긴다() {
        when(naver.relevant(eq("두쫀쿠"), anyInt())).thenReturn(List.of(news("두쫀쿠 열풍", "https://news/a")));
        when(gemini.judgeArticles(anyList())).thenThrow(new GeminiQuotaExceededException(Instant.now().plusSeconds(3600)));

        TrendArticlePicker.Result result = picker.pick(request("두쫀쿠", null, List.of()));

        assertThat(result.unavailable()).isTrue();
        assertThat(result.reason()).contains("한도");
        verify(gemini, times(1)).judgeArticles(anyList());

        // 한도를 다 쓴 상태면 기사를 모으지도 묻지도 않는다
        when(gemini.quotaExhausted()).thenReturn(true);
        assertThat(picker.pick(request("두쫀쿠", null, List.of())).unavailable()).isTrue();
        verify(gemini, times(1)).judgeArticles(anyList());
    }

    @Test
    void 다시_시도는_Gemini_클라이언트가_맡아_고르기는_실패를_바로_판단_못_함으로_남기고_키가_없어도_판단_못_함이다() {
        when(naver.relevant(eq("두쫀쿠"), anyInt())).thenReturn(List.of(news("두쫀쿠 열풍", "https://news/a")));
        // 메시지 없는 시간 초과 예외도 종류가 보이게 남긴다 (#137)
        when(gemini.judgeArticles(anyList())).thenThrow(new java.util.concurrent.CancellationException());

        TrendArticlePicker.Result failed = picker.pick(request("두쫀쿠", null, List.of()));

        assertThat(failed.unavailable()).isTrue();
        assertThat(failed.reason()).contains("CancellationException");
        verify(gemini, times(1)).judgeArticles(anyList());

        when(gemini.isEnabled()).thenReturn(false);
        assertThat(picker.pick(request("두쫀쿠", null, List.of())).unavailable()).isTrue();
    }

    @Test
    void 로마자_이름을_검색_키워드에_덧붙이되_이미_있으면_그대로_둔다() {
        assertThat(TrendArticlePicker.withRomanized(List.of("두쫀쿠"), "Dujjonku")).containsExactly("두쫀쿠", "Dujjonku");
        assertThat(TrendArticlePicker.withRomanized(List.of("KATSEYE"), "katseye")).containsExactly("KATSEYE");
        assertThat(TrendArticlePicker.withRomanized(List.of("두쫀쿠"), " ")).containsExactly("두쫀쿠");
    }

    @Test
    void 검색어는_이름과_다른_키워드까지_최대_세_개만_검색한다() {
        picker.pick(request("캣츠아이", null, List.of("캣츠아이", "KATSEYE", "하이브 걸그룹", "LA")));

        verify(naver).relevant(eq("캣츠아이"), anyInt());
        verify(naver).relevant(eq("KATSEYE"), anyInt());
        verify(naver).relevant(eq("하이브 걸그룹"), anyInt());
        verify(naver, never()).relevant(eq("LA"), anyInt());
    }

    @SuppressWarnings("unchecked")
    private List<JudgeEntry> captureEntries(int calls) {
        ArgumentCaptor<List<JudgeEntry>> captor = ArgumentCaptor.forClass(List.class);
        verify(gemini, times(calls)).judgeArticles(captor.capture());
        return captor.getAllValues().get(calls - 1);
    }

    private static ArticleJudgment judgment(int mainId, TrendDescriptionVerdict verdict) {
        return new ArticleJudgment(Set.of(mainId), mainId, "주제 기사", verdict, List.of());
    }

    private static TrendArticlePicker.Request request(String name, String currentUrl, List<String> keywords) {
        return new TrendArticlePicker.Request(name, "FOOD", keywords, "설명", currentUrl, List.of());
    }

    private static TrendSignal news(String title, String url) {
        return new TrendSignal(TrendSignal.NAVER_NEWS, "q", title, "요약", url);
    }
}
