package com.init.kwave.artist.repository;

import com.init.kwave.artist.entity.Member;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MemberRepository extends JpaRepository<Member, Integer> {

    List<Member> findByArtistArtistId(Integer artistId);

    // 그룹 안 표시 순서대로 (순서가 같으면 먼저 넣은 멤버부터)
    List<Member> findByArtistArtistIdOrderByMemberOrderAscMemberIdAsc(Integer artistId);

    // 이 솔로 아티스트로 이어진 멤버 행 (원래 그룹을 같이 읽는다)
    @EntityGraph(attributePaths = "artist")
    List<Member> findBySoloArtistArtistIdOrderByMemberIdAsc(Integer soloArtistId);
}
