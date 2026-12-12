package com.init.kwave.artist.dto;

import com.init.kwave.artist.entity.Member;
import com.init.kwave.common.util.SupportedLanguage;

import java.util.Map;

// name 은 요청 언어로 보여 줄 이름 (ko 는 한글 활동명, en·zh·ja 는 영문 활동명, 영문이 없으면 한글).
// 위키미디어 사진은 화면에 photoAuthor·photoLicense 를, Spotify 사진은 photoLicense("Spotify 제공" 등)와 photoPage 링크를 표시해야 한다.
// photoSource·photoLicense 의 한국어 고정 문구(위키미디어 공용, Spotify 제공)는 요청 언어로 바꾼다. CC BY 4.0 같은 라이선스 이름은 그대로.
// soloArtistId 는 이 멤버의 솔로 아티스트 ID (아티스트 상세 /api/v1/artists/{artistId} 로 이동), 솔로 활동이 없으면 null
public record MemberResponse(
        Integer memberId,
        String name,
        String nameKo,
        String nameEn,
        Integer memberOrder,
        Boolean isFormer,
        String photoUrl,
        String photoSource,
        String photoAuthor,
        String photoLicense,
        String photoPage,
        Integer soloArtistId
) {
    public static MemberResponse from(Member member, String language) {
        String name = !SupportedLanguage.KOREAN.equals(language) && member.getNameEn() != null
                ? member.getNameEn()
                : member.getName();
        return new MemberResponse(
                member.getMemberId(),
                name,
                member.getName(),
                member.getNameEn(),
                member.getMemberOrder(),
                member.getIsFormer(),
                member.getPhotoUrl(),
                localizedPhotoText(member.getPhotoSource(), language),
                member.getPhotoAuthor(),
                localizedPhotoText(member.getPhotoLicense(), language),
                member.getPhotoPage(),
                member.getSoloArtist() == null ? null : member.getSoloArtist().getArtistId()
        );
    }

    private static final Map<String, Map<String, String>> PHOTO_TEXTS = Map.of(
            "위키미디어 공용", Map.of("en", "Wikimedia Commons", "ja", "ウィキメディア・コモンズ", "zh", "维基共享资源"),
            "Spotify 제공", Map.of("en", "Courtesy of Spotify", "ja", "Spotify提供", "zh", "由Spotify提供"),
            "Deezer 제공", Map.of("en", "Courtesy of Deezer", "ja", "Deezer提供", "zh", "由Deezer提供"));

    // 사진 출처·라이선스 고정 문구의 요청 언어 표기. 고정 문구가 아니거나 한국어 요청이면 원문 그대로
    private static String localizedPhotoText(String text, String language) {
        Map<String, String> texts = text == null ? null : PHOTO_TEXTS.get(text);
        return texts == null ? text : texts.getOrDefault(language, text);
    }
}
