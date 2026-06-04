package com.init.kwave.artist.dto;

import com.init.kwave.artist.entity.Member;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class MemberResponse {

    private Integer memberId;
    private String name;
    private String photoUrl;

    public static MemberResponse from(Member member) {
        return MemberResponse.builder()
                .memberId(member.getMemberId())
                .name(member.getName())
                .photoUrl(member.getPhotoUrl())
                .build();
    }
}