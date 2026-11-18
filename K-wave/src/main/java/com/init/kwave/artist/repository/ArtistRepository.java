package com.init.kwave.artist.repository;

import com.init.kwave.artist.entity.Artist;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ArtistRepository extends JpaRepository<Artist, Integer>, JpaSpecificationExecutor<Artist> {
    @Query("select distinct trim(a.generation) from Artist a where a.generation is not null and trim(a.generation) <> '' order by trim(a.generation)")
    List<String> findGenerations();
    boolean existsByName(String name);

    // 트렌드 차트(Apple Music)의 아티스트 ID 로 우리 아티스트를 찾는다
    @Query("select a.artistId from Artist a where a.itunesId = :itunesId")
    List<Integer> findIdsByItunesId(@Param("itunesId") String itunesId);

    boolean existsByExternalArtistId(String externalArtistId);

    Optional<Artist> findByExternalArtistId(String externalArtistId);

    // content_id -> artist 역조회 (찜처럼 content_id 만 들고 있는 쪽에서 아티스트 상세를 찾을 때 사용)
    Optional<Artist> findByContent_ContentId(Integer contentId);

    // 전체 조회 시 content 를 함께 로드한다 (목록/추천의 N+1 방지)
    @Override
    @EntityGraph(attributePaths = {"content"})
    List<Artist> findAll();

    // 조건(Specification) 조합 + 목록 페이지 조회 (N+1 방지)
    @Override
    @EntityGraph(attributePaths = {"content"})
    Page<Artist> findAll(Specification<Artist> spec, Pageable pageable);
}
