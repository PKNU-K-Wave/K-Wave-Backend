package com.init.kwave.trend.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.init.kwave.trend.client.AppleMusicChartClient.ChartSong;
import com.init.kwave.trend.client.NetflixTop10Client.WeeklyShow;
import com.init.kwave.trend.client.TmdbTvClient.TvInfo;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 외부 응답 형식 파싱 (실제 2026-11-17 응답에서 줄인 샘플)
class TrendClientParseTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void Apple_차트는_결과_순서가_순위고_커버를_300_크기로_바꾼다() throws Exception {
        String json = """
                {"feed":{"title":"인기곡","results":[
                  {"artistName":"아일릿","id":"6818511627","name":"체포하겠어","artistId":"1734551937",
                   "artworkUrl100":"https://is1-ssl.mzstatic.com/image/thumb/a/Cover.jpg/100x100bb.jpg",
                   "url":"https://music.apple.com/kr/album/x?i=6818511627"},
                  {"artistName":"리센느","id":"111","name":"With","artistUrl":"u"}
                ]}}""";

        List<ChartSong> songs = AppleMusicChartClient.parse(mapper.readTree(json));

        assertThat(songs).hasSize(2);
        assertThat(songs.get(0)).isEqualTo(new ChartSong(1, "6818511627", "체포하겠어", "1734551937", "아일릿",
                "https://is1-ssl.mzstatic.com/image/thumb/a/Cover.jpg/300x300bb.jpg",
                "https://music.apple.com/kr/album/x?i=6818511627"));
        assertThat(songs.get(1).rank()).isEqualTo(2);
        assertThat(songs.get(1).artistId()).isNull();
        assertThat(songs.get(1).artworkUrl()).isNull();
    }

    @Test
    void Netflix_는_한국_TV_의_가장_최근_주만_순위대로_읽는다() throws Exception {
        String tsv = String.join("\n",
                "country_name\tcountry_iso2\tweek\tcategory\tweekly_rank\tshow_title\tseason_title\tcumulative_weeks_in_top_10",
                "South Korea\tKR\t2026-11-01\tTV\t1\tOld Show\tOld Show: Season 1\t3",
                "South Korea\tKR\t2026-11-08\tTV\t2\tDoctor X: Mafia in White\tDoctor X: Mafia in White: Limited Series\t5",
                "South Korea\tKR\t2026-11-08\tFilms\t1\tThe Hobbit\tN/A\t1",
                "Japan\tJP\t2026-11-08\tTV\t1\tJapan Show\tN/A\t1",
                "South Korea\tKR\t2026-11-08\tTV\t1\tDead-End Job\tDead-End Job: Limited Series\t2",
                "South Korea\tKR\t2026-11-08\tTV\t3\tI am Solo\tI am Solo: Part 34\t5",
                "broken line");

        List<WeeklyShow> shows = NetflixTop10Client.parseLatestKoreaTv(new StringReader(tsv));

        LocalDate week = LocalDate.of(2026, 11, 8);
        assertThat(shows).containsExactly(
                new WeeklyShow(week, 1, "Dead-End Job", "Limited Series", 2),
                new WeeklyShow(week, 2, "Doctor X: Mafia in White", "Limited Series", 5),
                new WeeklyShow(week, 3, "I am Solo", "Part 34", 5));
    }

    @Test
    void Netflix_는_시즌이_N_A_면_null_열이_없으면_실패한다() throws Exception {
        String tsv = "country_iso2\tweek\tcategory\tweekly_rank\tshow_title\tseason_title\tcumulative_weeks_in_top_10\n"
                + "KR\t2026-11-08\tTV\t1\tSolo Show\tN/A\t1";
        assertThat(NetflixTop10Client.parseLatestKoreaTv(new StringReader(tsv)).get(0).seasonTitle()).isNull();
        assertThat(NetflixTop10Client.parseLatestKoreaTv(new StringReader(""))).isEmpty();
        assertThatThrownBy(() -> NetflixTop10Client.parseLatestKoreaTv(new StringReader("week\tcategory\n")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("country_iso2");
    }

    @Test
    void 데이터랩은_첫_검색어_묶음의_주간_비율을_읽는다() throws Exception {
        var points = NaverDataLabClient.parse(mapper.readTree("""
                {"results":[{"title":"대방어","keywords":["대방어","방어회"],"data":[
                  {"period":"2026-11-02","ratio":72.8},{"period":"2026-11-09","ratio":100}]}]}"""));

        assertThat(points).containsExactly(
                new NaverDataLabClient.WeekPoint(LocalDate.of(2026, 11, 2), 72.8),
                new NaverDataLabClient.WeekPoint(LocalDate.of(2026, 11, 9), 100.0));
        assertThat(NaverDataLabClient.parse(mapper.readTree("{\"results\":[]}"))).isEmpty();
    }

    @Test
    void 데이터랩_비교는_첫_묶음이_대상_둘째가_기준() throws Exception {
        var comparison = NaverDataLabClient.parseComparison(mapper.readTree("""
                {"results":[
                  {"title":"베스티","data":[{"period":"2026-11-09","ratio":100}]},
                  {"title":"떡볶이","data":[{"period":"2026-11-02","ratio":11.2},{"period":"2026-11-09","ratio":11.6}]}]}"""));

        assertThat(comparison.target()).containsExactly(new NaverDataLabClient.WeekPoint(LocalDate.of(2026, 11, 9), 100.0));
        assertThat(comparison.anchor()).hasSize(2);
        assertThat(NaverDataLabClient.parseComparison(mapper.readTree("{\"results\":[]}")).anchor()).isEmpty();
    }

    @Test
    void TMDB_는_영어_제목이_같은_작품을_고르고_한국어_원제와_간체_중국어를_쓴다() throws Exception {
        var results = mapper.readTree("""
                [{"id":1,"name":"Dead End","origin_country":["US"]},
                 {"id":2,"name":"Dead-End Job","original_name":"막다른 직장","original_language":"ko",
                  "origin_country":["KR"],"poster_path":"/p.jpg"}]""");
        var translations = mapper.readTree("""
                {"translations":[
                  {"iso_639_1":"zh","iso_3166_1":"TW","data":{"name":"繁體"}},
                  {"iso_639_1":"zh","iso_3166_1":"CN","data":{"name":"简体"}},
                  {"iso_639_1":"ja","iso_3166_1":"JP","data":{"name":"日本語"}},
                  {"iso_639_1":"ko","iso_3166_1":"KR","data":{"name":""}}]}""");

        var picked = TmdbTvClient.pick(results, "dead-end job");
        TvInfo info = TmdbTvClient.toInfo(picked, translations);

        assertThat(info).isEqualTo(new TvInfo(2, "막다른 직장", "Dead-End Job", "日本語", "简体",
                "https://image.tmdb.org/t/p/w342/p.jpg", true));
        assertThat(TmdbTvClient.pick(results, "Unknown").path("id").asInt()).isEqualTo(1);
        assertThat(TmdbTvClient.pick(mapper.readTree("[]"), "x")).isNull();
    }
}
