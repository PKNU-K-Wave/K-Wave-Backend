package com.init.kwave.song.repository;

import com.init.kwave.common.response.YearCountRow;
import com.init.kwave.song.entity.Song;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SongRepository extends JpaRepository<Song, Integer>, JpaSpecificationExecutor<Song> {

    List<Song> findByArtistArtistId(Integer artistId);

    boolean existsByExternalMusicId(String externalMusicId);

    Optional<Song> findByExternalMusicId(String externalMusicId);

    // content_id -> song 역조회 (찜처럼 content_id 만 들고 있는 쪽에서 곡 상세를 찾을 때 사용)
    Optional<Song> findByContent_ContentId(Integer contentId);

    // 트렌드 차트(Apple Music)의 곡 ID 로 우리 곡을 찾는다 (iTunes track id 는 Apple Music 곡 ID 와 같다)
    @Query("select s.songId from Song s where s.itunesTrackId = :itunesTrackId")
    List<Integer> findIdsByItunesTrackId(@Param("itunesTrackId") String itunesTrackId);

    // 전체 조회 시 artist·content 를 함께 로드한다 (목록/추천의 N+1 방지)
    @Override
    @EntityGraph(attributePaths = {"artist", "content"})
    List<Song> findAll();

    // 조건(Specification) 조합 + 목록 페이지 조회 (N+1 방지)
    @Override
    @EntityGraph(attributePaths = {"artist", "content"})
    Page<Song> findAll(Specification<Song> spec, Pageable pageable);

    // 여러 content_id 의 곡을 가수와 함께 조회한다 (개인화 추천 카드용)
    @EntityGraph(attributePaths = {"artist", "content"})
    List<Song> findByContent_ContentIdIn(Collection<Integer> contentIds);

    // 개인화 추천 후보용 곡 전체 (필요한 컬럼만)
    @Query("""
            SELECT new com.init.kwave.song.repository.SongCandidateRow(
                s.content.contentId, s.artist.artistId, s.genreMain, s.genreScores, s.releaseDate, s.isTitleTrack,
                s.lastfmListeners)
            FROM Song s
            """)
    List<SongCandidateRow> findAllCandidateRows();

    // 챗봇 비슷한 곡 찾기용 곡 전체의 분위기·장르 점수 (필요한 컬럼만)
    @Query("""
            SELECT new com.init.kwave.song.repository.SongScoreRow(
                s.songId, s.content.contentId, a.artistId, s.title, s.moodScores, s.genreScores)
            FROM Song s JOIN s.artist a
            """)
    List<SongScoreRow> findAllScoreRows();

    // 카테고리 추천 후보용 곡 전체 (필요한 컬럼만, 곡 ID 순)
    @Query("""
            SELECT new com.init.kwave.song.repository.SongRecommendationRow(
                s.songId, s.title, s.featuring, a.artistId, a.name, a.isGroup)
            FROM Song s JOIN s.artist a
            ORDER BY s.songId
            """)
    List<SongRecommendationRow> findAllRecommendationRows();

    // 곡 ID 들로 곡을 가수·콘텐츠와 함께 조회한다 (추천 상위 결과 응답용)
    @EntityGraph(attributePaths = {"artist", "content"})
    List<Song> findBySongIdIn(Collection<Integer> songIds);

    // CSV music_id → content_id 짝 전체 (번역 적재용)
    @Query("SELECT s.externalMusicId AS externalMusicId, s.content.contentId AS contentId FROM Song s")
    List<MusicIdContentId> findAllMusicIdContentIds();

    interface MusicIdContentId {
        String getExternalMusicId();

        Integer getContentId();
    }

    // 발매 연도별 곡 수 (발매일 없는 곡은 빼고, 연도 오름차순)
    @Query("""
            SELECT YEAR(s.releaseDate) AS releaseYear, COUNT(s) AS total
            FROM Song s
            WHERE s.releaseDate IS NOT NULL
            GROUP BY YEAR(s.releaseDate)
            ORDER BY YEAR(s.releaseDate)
            """)
    List<YearCountRow> countByReleaseYear();

    // 곡이 하나라도 있는 아티스트 id 목록 (추천의 연결 여부 판정용)
    @Query("SELECT DISTINCT s.artist.artistId FROM Song s")
    List<Integer> findDistinctArtistIds();
}