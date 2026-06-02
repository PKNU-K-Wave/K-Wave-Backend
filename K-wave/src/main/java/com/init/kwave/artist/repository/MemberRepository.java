package com.init.kwave.artist.repository;

import com.init.kwave.artist.entity.Member;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MemberRepository extends JpaRepository<Member, Integer> {

    List<Member> findByArtistArtistId(Integer artistId);
}