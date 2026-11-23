package com.init.kwave.trend.dto;

import com.init.kwave.trend.entity.TrendChartEntry;

// 차트 카드 하나. 우리 DB 에 있으면 songId·artistId(곡) 또는 contentId(영상)로 상세에 연결한다 (없으면 null)
public record TrendChartItemResponse(
        int rank,
        String title,
        // 실제로 보여 준 제목의 언어. 번역이 없으면 저장된 제목의 언어 (보통 ko, 한국어 제목을 못 찾은 Netflix 작품은 en)
        String resolvedLanguage,
        // Apple 은 아티스트명(연결된 아티스트면 요청 언어 이름), Netflix 는 시즌 (예: Season 2)
        String subtitle,
        String imageUrl,
        String externalUrl,
        // Netflix 누적 순위권 주 수, 1 이면 이번 주 새로 진입
        Integer weeksInTop10,
        // Netflix 한국 작품 여부 (TMDB 로 못 찾으면 null)
        Boolean isKorean,
        Integer contentId,
        Integer songId,
        Integer artistId
) {
    // songTitle·artistName 은 연결된 곡·아티스트의 요청 언어 번역 (TrendSongNameLoader). 없으면 null 이고 차트 원문을 쓴다
    public static TrendChartItemResponse from(TrendChartEntry entry, String language, String songTitle, String artistName) {
        String translated = entry.titleIn(language) != null ? entry.titleIn(language) : songTitle;
        return new TrendChartItemResponse(
                entry.getRankNo(),
                translated == null ? entry.getTitle() : translated,
                translated == null ? entry.titleLanguage() : language,
                artistName == null ? entry.getSubtitle() : artistName,
                entry.getImageUrl(),
                entry.getExternalUrl(),
                entry.getWeeksInTop10(),
                entry.getIsKorean(),
                entry.getContentId(),
                entry.getSongId(),
                entry.getArtistId());
    }
}
