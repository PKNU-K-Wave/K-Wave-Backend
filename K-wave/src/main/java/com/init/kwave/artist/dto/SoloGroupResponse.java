package com.init.kwave.artist.dto;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.entity.Member;
import com.init.kwave.common.util.SupportedLanguage;

// 솔로 아티스트의 원래 그룹 한 곳. name 은 요청 언어 그룹 이름, memberName 은 그 그룹에서의 활동명
// (ko 는 한글, 다른 언어는 영문 활동명, 영문이 없으면 한글)
public record SoloGroupResponse(
        Integer artistId,
        String name,
        String repImgUrl,
        String memberName,
        Boolean isFormer
) {
    public static SoloGroupResponse from(Member member, String translatedGroupName, String language) {
        Artist group = member.getArtist();
        String memberName = !SupportedLanguage.KOREAN.equals(language) && member.getNameEn() != null
                ? member.getNameEn()
                : member.getName();
        return new SoloGroupResponse(
                group.getArtistId(),
                translatedGroupName == null ? group.getName() : translatedGroupName,
                group.getRepImgUrl(),
                memberName,
                member.getIsFormer()
        );
    }
}
