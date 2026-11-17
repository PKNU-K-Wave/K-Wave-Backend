package com.init.kwave.trend.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;

// Netflix 영어 제목으로 TMDB TV 작품을 찾아 한국어 원제·포스터·번역 제목·제작 국가를 붙인다.
// TMDB_READ_TOKEN 이 없으면 아무것도 찾지 않는다 (Netflix 영어 제목만으로 저장)
@Component
public class TmdbTvClient {

    private static final Logger log = LoggerFactory.getLogger(TmdbTvClient.class);
    private static final String POSTER_BASE = "https://image.tmdb.org/t/p/w342";
    private static final String KOREA = "KR";

    public record TvInfo(long tmdbId, String titleKo, String titleEn, String titleJa, String titleZh,
                         String posterUrl, boolean korean) {
    }

    private final ObjectMapper mapper;
    private final RestClient client;
    private final String token;

    @Autowired
    public TmdbTvClient(ObjectMapper mapper, @Value("${TMDB_READ_TOKEN:}") String token) {
        this(mapper, token, buildClient());
    }

    TmdbTvClient(ObjectMapper mapper, String token, RestClient client) {
        this.mapper = mapper;
        this.token = token;
        this.client = client;
    }

    private static RestClient buildClient() {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(15));
        return RestClient.builder().baseUrl("https://api.themoviedb.org/3").requestFactory(factory).build();
    }

    public boolean isEnabled() {
        return token != null && !token.isBlank();
    }

    /** 영어 제목으로 TV 작품을 찾는다. 토큰이 없거나 못 찾거나 호출이 실패하면 empty **/
    public Optional<TvInfo> findByEnglishTitle(String englishTitle) {
        if (!isEnabled() || englishTitle == null || englishTitle.isBlank()) {
            return Optional.empty();
        }
        try {
            JsonNode search = get("/search/tv?query={q}&language=en-US", englishTitle);
            JsonNode show = pick(search.path("results"), englishTitle);
            if (show == null) {
                return Optional.empty();
            }
            JsonNode translations = get("/tv/{id}/translations", show.path("id").asLong());
            return Optional.of(toInfo(show, translations));
        } catch (Exception e) {
            log.warn("TMDB 에서 '{}' 를 찾지 못했습니다: {}", englishTitle, e.getMessage());
            return Optional.empty();
        }
    }

    private JsonNode get(String uri, Object... variables) throws Exception {
        String body = client.get().uri(uri, variables)
                .header("Authorization", "Bearer " + token)
                .header("Accept", "application/json")
                .retrieve().body(String.class);
        return mapper.readTree(body);
    }

    /** 검색 결과 중 영어 제목이 정확히 같은 작품, 없으면 첫 번째 **/
    static JsonNode pick(JsonNode results, String englishTitle) {
        if (results == null || !results.isArray() || results.isEmpty()) {
            return null;
        }
        String wanted = englishTitle.trim().toLowerCase(Locale.ROOT);
        for (JsonNode result : results) {
            if (wanted.equals(result.path("name").asText().trim().toLowerCase(Locale.ROOT))) {
                return result;
            }
        }
        return results.get(0);
    }

    static TvInfo toInfo(JsonNode show, JsonNode translations) {
        boolean korean = false;
        for (JsonNode country : show.path("origin_country")) {
            korean |= KOREA.equals(country.asText());
        }
        String titleKo = translatedName(translations, "ko", null);
        if (titleKo == null && "ko".equals(show.path("original_language").asText())) {
            titleKo = blankToNull(show.path("original_name").asText());
        }
        String titleEn = blankToNull(show.path("name").asText());
        String posterPath = blankToNull(show.path("poster_path").asText());
        return new TvInfo(show.path("id").asLong(), titleKo, titleEn,
                translatedName(translations, "ja", null), translatedName(translations, "zh", "CN"),
                posterPath == null ? null : POSTER_BASE + posterPath, korean);
    }

    // 언어 코드가 같은 번역 이름. preferredCountry 가 있으면 그 지역 번역을 먼저 쓴다 (중국어는 간체 CN 우선)
    private static String translatedName(JsonNode translations, String language, String preferredCountry) {
        String fallback = null;
        for (JsonNode translation : translations.path("translations")) {
            if (!language.equals(translation.path("iso_639_1").asText())) {
                continue;
            }
            String name = blankToNull(translation.path("data").path("name").asText());
            if (name == null) {
                continue;
            }
            if (preferredCountry == null || preferredCountry.equals(translation.path("iso_3166_1").asText())) {
                return name;
            }
            if (fallback == null) {
                fallback = name;
            }
        }
        return fallback;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
