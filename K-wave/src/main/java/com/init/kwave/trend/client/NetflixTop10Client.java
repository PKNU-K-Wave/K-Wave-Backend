package com.init.kwave.trend.client;

import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

// Netflix Top 10 국가별 주간 순위 TSV (키 없음, 매주 화요일 공개). 전체 기간이 한 파일(약 33MB)이라 스트림으로 읽는다
@Component
public class NetflixTop10Client {

    private static final URI COUNTRY_TSV = URI.create("https://www.netflix.com/tudum/top10/data/all-weeks-countries.tsv");
    private static final String KOREA = "KR";
    private static final String TV = "TV";
    private static final String NOT_AVAILABLE = "N/A";

    // week 는 주간 마지막 날(일요일)
    public record WeeklyShow(LocalDate week, int rank, String showTitle, String seasonTitle, int weeksInTop10) {
    }

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build();

    /** 한국 TV 순위 중 가장 최근 주 **/
    public List<WeeklyShow> fetchLatestKoreaTv() {
        HttpRequest request = HttpRequest.newBuilder(COUNTRY_TSV).timeout(Duration.ofMinutes(2)).GET().build();
        try {
            HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() != 200) {
                response.body().close();
                throw new IllegalStateException("Netflix Top 10 응답 코드 " + response.statusCode());
            }
            try (Reader reader = new InputStreamReader(response.body(), StandardCharsets.UTF_8)) {
                return parseLatestKoreaTv(reader);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Netflix Top 10 을 받지 못했습니다", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Netflix Top 10 수신이 중단되었습니다", e);
        }
    }

    /** TSV 에서 country_iso2=KR, category=TV 인 행 중 가장 최근 주만 순위대로 돌려준다 **/
    public static List<WeeklyShow> parseLatestKoreaTv(Reader reader) throws IOException {
        BufferedReader lines = new BufferedReader(reader);
        String header = lines.readLine();
        if (header == null) {
            return List.of();
        }
        Columns columns = Columns.of(header.split("\t", -1));
        List<WeeklyShow> shows = new ArrayList<>();
        LocalDate latest = null;
        String line;
        while ((line = lines.readLine()) != null) {
            String[] cells = line.split("\t", -1);
            if (cells.length <= columns.max() || !KOREA.equals(cells[columns.country])
                    || !TV.equals(cells[columns.category])) {
                continue;
            }
            LocalDate week = LocalDate.parse(cells[columns.week]);
            if (latest == null || week.isAfter(latest)) {
                latest = week;
                shows.clear();
            }
            if (week.equals(latest)) {
                shows.add(new WeeklyShow(week, Integer.parseInt(cells[columns.rank]), cells[columns.show],
                        season(cells[columns.show], cells[columns.season]), parseIntOrZero(cells[columns.weeks])));
            }
        }
        shows.sort(Comparator.comparingInt(WeeklyShow::rank));
        return shows;
    }

    // "Dead-End Job: Limited Series" → "Limited Series". N/A·빈칸은 null
    static String season(String showTitle, String seasonTitle) {
        if (seasonTitle == null || seasonTitle.isBlank() || NOT_AVAILABLE.equals(seasonTitle)) {
            return null;
        }
        String prefix = showTitle + ": ";
        return seasonTitle.startsWith(prefix) ? seasonTitle.substring(prefix.length()) : seasonTitle;
    }

    private static int parseIntOrZero(String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // 열 순서가 바뀌어도 이름으로 찾는다
    private record Columns(int country, int week, int category, int rank, int show, int season, int weeks) {
        static Columns of(String[] header) {
            return new Columns(index(header, "country_iso2"), index(header, "week"), index(header, "category"),
                    index(header, "weekly_rank"), index(header, "show_title"), index(header, "season_title"),
                    index(header, "cumulative_weeks_in_top_10"));
        }

        int max() {
            return Math.max(Math.max(Math.max(country, week), Math.max(category, rank)),
                    Math.max(Math.max(show, season), weeks));
        }

        private static int index(String[] header, String name) {
            for (int i = 0; i < header.length; i++) {
                if (name.equals(header[i].trim())) {
                    return i;
                }
            }
            throw new IllegalStateException("Netflix Top 10 TSV 에 " + name + " 열이 없습니다");
        }
    }
}
