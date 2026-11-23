package com.init.kwave.artist.dto;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.entity.ArtistTranslation;
import com.init.kwave.artist.service.AgencyGroups;
import com.init.kwave.common.util.SupportedLanguage;
import com.init.kwave.generation.Generation;

public record ArtistResponse(
        Integer artistId,
        Integer contentId,
        String name,
        // 실제로 보여 준 이름의 언어. 번역이 없어 한국어로 대신 보여 주면 ko
        String resolvedLanguage,
        Boolean isGroup,
        String repImgUrl,
        String fandomName,
        String instagramUrl,
        String itunesId,
        // 세대 필터 값(1세대 등 저장값). 화면 표시는 generationName
        String generation,
        // 요청 언어 세대 이름 (ko 4세대, en 4th Gen, ja 第4世代, zh 第四代)
        String generationName,
        Integer debutYear,
        String agency,
        // 그룹사로 묶이는 레이블이면 그룹사 이름(HYBE), 아니면 agency 와 같다
        String agencyGroup,
        String genres,
        String description,
        String fandomCulture,
        Integer trackTotal,
        // Last.fm 상위 5곡 평균 청취자 수 (못 찾은 아티스트는 null)
        Integer lastfmListeners
) {
    // translatedName 은 요청 언어 이름(content_translation), translation 은 요청 언어 소개·팬덤(artist_translation).
    // 없으면 한국어 원문을 쓴다. 소개·팬덤 번역이 있으면 팬덤명도 번역값을 그대로 쓴다 (공식 팬덤명이 없으면 null)
    public static ArtistResponse from(Artist artist, String translatedName, ArtistTranslation translation, String language) {
        return new ArtistResponse(
                artist.getArtistId(),
                artist.getContent().getContentId(),
                translatedName == null ? artist.getName() : translatedName,
                translatedName == null ? SupportedLanguage.KOREAN : language,
                artist.getIsGroup(),
                artist.getRepImgUrl(),
                translation == null ? artist.getFandomName() : translation.getFandomName(),
                artist.getInstagramUrl(),
                artist.getItunesId(),
                artist.getGeneration(),
                Generation.displayName(artist.getGeneration(), language),
                artist.getDebutYear(),
                artist.getAgency(),
                AgencyGroups.displayGroup(artist.getAgency()),
                artist.getGenres(),
                translation == null ? artist.getDescription() : translation.getDescription(),
                translation == null ? artist.getFandomCulture() : translation.getFandomCulture(),
                artist.getTrackTotal(),
                artist.getLastfmListeners()
        );
    }
}
