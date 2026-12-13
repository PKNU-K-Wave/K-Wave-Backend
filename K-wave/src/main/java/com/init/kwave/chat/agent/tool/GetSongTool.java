package com.init.kwave.chat.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.init.kwave.chat.agent.ChatTool;
import com.init.kwave.chat.agent.ToolResult;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.song.dto.SongResponse;
import com.init.kwave.song.service.SongService;
import com.init.kwave.video.dto.VideoResponse;
import com.init.kwave.video.service.VideoService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.init.kwave.chat.agent.tool.AgentCards.*;
import static com.init.kwave.chat.agent.tool.ToolArgs.*;

/** 곡 상세: 가수·발매일·장르·분위기, OST 면 어느 작품의 OST 인지 */
@Order(6)
@Component
@RequiredArgsConstructor
class GetSongTool implements ChatTool {

    private final SongService songService;
    private final VideoService videoService;
    private final ContentRelationRepository relations;

    @Override
    public String name() {
        return "get_song";
    }

    @Override
    public String description() {
        return "Details of a song by songId: singer (artistId), release date, genre, mood, and which drama or movie it is an OST of.";
    }

    @Override
    public Map<String, Object> parameters() {
        return object(Map.of("songId", integer("songId from search_catalog, get_video or get_artist")), "songId");
    }

    @Override
    public ToolResult execute(JsonNode args, String language) {
        SongResponse s = songService.getSong(requiredInt(args, "songId"), language);
        List<VideoResponse> videos = relations.findOstVideoContentIds(s.contentId()).stream().limit(2)
                .map(id -> videoService.getVideo(id, language)).toList();
        Map<String, Object> summary = row(
                "songId", s.songId(), "title", s.title(), "artist", s.artistName(), "artistId", s.artistId(),
                "featuring", s.featuring(), "releaseDate", s.releaseDate() == null ? null : s.releaseDate().toString(),
                "genre", s.genreMain(), "mood", s.moodMain(),
                "ostOf", videos.stream().map(v -> row("videoId", v.contentId(), "title", v.title(),
                        "type", v.type() == null ? null : v.type().toLowerCase(Locale.ROOT), "year", year(v.releaseDate()))).toList());
        List<RecommendationResponse> cards = new ArrayList<>();
        cards.add(song(s));
        videos.forEach(v -> cards.add(video(v.contentId(), v.type(), v.title(), v.director(), v.posterUrl(), v.genres(), v.description())));
        return ToolResult.detail(summary, cards);
    }
}
