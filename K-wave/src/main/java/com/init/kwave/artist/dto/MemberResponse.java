package com.init.kwave.artist.dto;

import com.init.kwave.artist.entity.Member;
import com.init.kwave.common.util.SupportedLanguage;

// name 은 요청 언어로 보여 줄 이름 (ko 는 한글 활동명, en·zh·ja 는 영문 활동명, 영문이 없으면 한글).
// 위키미디어 사진은 화면에 photoAuthor·photoLicense 를, Spotify 사진은 "Spotify 제공"과 photoPage 링크를 표시해야 한다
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
        String photoPage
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
                member.getPhotoSource(),
                member.getPhotoAuthor(),
                member.getPhotoLicense(),
                member.getPhotoPage()
        );
    }
}
