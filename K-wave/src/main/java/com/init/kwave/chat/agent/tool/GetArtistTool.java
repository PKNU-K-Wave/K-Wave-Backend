package com.init.kwave.chat.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.init.kwave.artist.dto.ArtistResponse;
import com.init.kwave.artist.dto.MemberResponse;
import com.init.kwave.artist.dto.SoloGroupResponse;
import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.chat.agent.ChatTool;
import com.init.kwave.chat.agent.ToolResult;
import com.init.kwave.recommendation.dto.RecommendationResponse;
import com.init.kwave.song.dto.SongResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static com.init.kwave.chat.agent.tool.AgentCards.*;
import static com.init.kwave.chat.agent.tool.ToolArgs.*;

/** 아티스트 상세: 세대·데뷔·소속사·같은 소속사 아티스트·팬덤·멤버·원래 그룹(솔로)·인기곡 */
@Order(5)
@Component
@RequiredArgsConstructor
class GetArtistTool implements ChatTool {

    static final int MAX_SONGS = 8;
    static final int MAX_SAME_AGENCY = 6;
    private final ArtistService artistService;

    @Override
    public String name() {
        return "get_artist";
    }

    @Override
    public String description() {
        return "Details of a K-pop artist by artistId: group or solo, generation, debut year, agency, other artists of the same agency, "
                + "fandom, members, original groups of a solo artist, and popular songs.";
    }

    @Override
    public Map<String, Object> parameters() {
        return object(Map.of("artistId", integer("artistId from search_catalog or get_song")), "artistId");
    }

    @Override
    public ToolResult execute(JsonNode args, String language) {
        Integer artistId = requiredInt(args, "artistId");
        ArtistResponse a = artistService.getArtist(artistId, language);
        List<MemberResponse> members = artistService.getMembers(artistId, language, true);
        List<SoloGroupResponse> groups = Boolean.TRUE.equals(a.isGroup()) ? List.of() : artistService.getSoloGroups(artistId, language);
        List<SongResponse> songs = artistService.getSongs(artistId, language).stream()
                .sorted(Comparator.comparing((SongResponse s) -> s.lastfmListeners() == null ? 0 : s.lastfmListeners()).reversed())
                .limit(MAX_SONGS).toList();
        List<ArtistResponse> sameAgency = artistService.getSameAgencyArtists(artistId, MAX_SAME_AGENCY, language);
        Map<String, Object> summary = row(
                "artistId", a.artistId(), "name", a.name(), "group", a.isGroup(), "generation", a.generationName(),
                "debutYear", a.debutYear(), "agency", a.agency(), "agencyGroup", a.agencyGroup(),
                "sameAgency", sameAgency.stream().map(o -> row("artistId", o.artistId(), "name", o.name())).toList(),
                "fandom", a.fandomName(),
                "about", clip(a.description(), 300),
                "members", members.stream().map(m -> row("name", m.name(), "former", Boolean.TRUE.equals(m.isFormer()) ? true : null)).toList(),
                "originalGroups", groups.stream().map(g -> row("artistId", g.artistId(), "name", g.name())).toList(),
                "popularSongs", songs.stream().map(s -> row("songId", s.songId(), "title", s.title(), "year", year(s.releaseDate()))).toList());
        List<RecommendationResponse> cards = new ArrayList<>();
        cards.add(artist(a));
        songs.forEach(s -> cards.add(song(s)));
        sameAgency.forEach(o -> cards.add(artist(o)));
        return ToolResult.detail(summary, cards);
    }
}
