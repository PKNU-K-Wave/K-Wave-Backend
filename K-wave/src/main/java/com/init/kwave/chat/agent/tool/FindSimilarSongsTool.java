package com.init.kwave.chat.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.init.kwave.chat.agent.ChatTool;
import com.init.kwave.chat.agent.ToolResult;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.song.dto.OstVideoResponse;
import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.song.service.SongService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.init.kwave.chat.agent.tool.AgentCards.*;
import static com.init.kwave.chat.agent.tool.ToolArgs.*;

/**
 * 비슷한 곡: 기준 곡과 분위기·장르 점수가 가까운 곡 (#165).
 * 기준 곡과 같은 영상의 곡은 빼고 한 영상에서 한 곡만 골라, "비슷한 분위기의 다른 드라마 OST" 를 물으면 다른 드라마 곡이 나온다.
 * 결과마다 어느 작품의 OST 인지(ostOf) 붙여 모델이 드라마 이름을 말할 수 있게 한다
 * 기준 곡 카드는 답에 이름이 나와도 보여 주지 않는다 (#171)
 */
@Order(11)
@Component
@RequiredArgsConstructor
class FindSimilarSongsTool implements ChatTool {

    static final int DEFAULT_LIMIT = 5;
    static final int MAX_LIMIT = 8;
    // 결과·기준 곡마다 보여 줄 OST 작품 수
    static final int OST_VIDEOS = 2;

    private final SongService songService;
    private final SongSimilarityIndex index;

    @Override
    public String name() {
        return "find_similar_songs";
    }

    @Override
    public String description() {
        return "Songs closest in mood and genre to a song (by songId), for 'songs like X' or 'OSTs with a similar mood to X'. "
                + "Leaves out the song itself and other songs from the same drama or movie, one song per drama or movie; "
                + "ostOf tells which drama or movie each song is an OST of. Get the songId with search_catalog query first.";
    }

    @Override
    public Map<String, Object> parameters() {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("songId", integer("songId of the song the user likes"));
        p.put("ostOnly", bool("Only OST songs (for drama or movie OSTs)"));
        p.put("limit", integer("Max results, default 5, up to 8"));
        return object(p, "songId");
    }

    @Override
    public ToolResult execute(JsonNode args, String language) {
        Integer songId = requiredInt(args, "songId");
        boolean ostOnly = Boolean.TRUE.equals(optionalBool(args, "ostOnly"));
        Integer asked = optionalInt(args, "limit");
        int limit = Math.max(1, Math.min(MAX_LIMIT, asked == null ? DEFAULT_LIMIT : asked));

        SongResponse base = songService.getSong(songId, language);
        List<SongSimilarityIndex.Match> matches = index.similar(songId, ostOnly, limit);
        List<SongResponse> found = songService.getSongsInOrder(matches.stream().map(SongSimilarityIndex.Match::songId).toList(), language);
        List<Integer> contentIds = new ArrayList<>(found.stream().map(SongResponse::contentId).toList());
        contentIds.add(base.contentId());
        Map<Integer, List<OstVideoResponse>> osts = songService.getOstVideosOfSongs(contentIds, language);

        Map<String, Object> baseRow = row("songId", base.songId(), "title", base.title(), "artist", base.artistName(),
                "genre", base.genreMain(), "mood", base.moodMain(), "ostOf", ostRows(osts.get(base.contentId())));
        if (!index.hasScores(songId)) {
            return ToolResult.of(row("base", baseRow, "note", "This song has no mood or genre scores in K-Wave, so similar songs cannot be found."),
                    List.of()).hiding("song-" + songId);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        List<RecommendationResponse> cards = new ArrayList<>();
        for (SongResponse s : found) {
            List<OstVideoResponse> videos = first(osts.get(s.contentId()), OST_VIDEOS);
            rows.add(row("songId", s.songId(), "title", s.title(), "artist", s.artistName(), "artistId", s.artistId(),
                    "ostOf", ostRows(videos), "genre", s.genreMain(), "mood", s.moodMain()));
            cards.add(song(s));
            videos.stream().limit(1).forEach(v -> cards.add(video(v.contentId(), v.type(), v.title(),
                    v.year() == null ? null : v.year().toString(), v.posterUrl(), List.of(), "")));
        }
        return ToolResult.of(row("base", baseRow, "results", rows), cards).hiding("song-" + songId);
    }

    private static List<Map<String, Object>> ostRows(List<OstVideoResponse> videos) {
        return first(videos, OST_VIDEOS).stream().map(v -> row("videoId", v.contentId(), "title", v.title(),
                "type", v.type() == null ? null : v.type().toLowerCase(Locale.ROOT), "year", v.year())).toList();
    }
}
