package com.init.kwave.artist.dto;

import com.init.kwave.artist.entity.Member;

public record MemberResponse(
        Integer memberId,
        String name,
        String photoUrl
) {
    public static MemberResponse from(Member member) {
        return new MemberResponse(
                member.getMemberId(),
                member.getName(),
                member.getPhotoUrl()
        );
    }
}