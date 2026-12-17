package com.init.kwave.song.repository;

import com.init.kwave.song.entity.Song;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

// 곡 ↔ 영상 OST_OF 관계를 곡 쪽에서 읽는다 (영상 → 곡 관계를 거꾸로, 한 번의 쿼리로 행을 만들어 N+1 방지)
public interface SongOstRepository extends Repository<Song, Integer> {

    // 이 곡이 OST 로 나온 영상들 (최근 작품 먼저)
    @Query("""
            SELECT new com.init.kwave.song.repository.OstVideoRow(
                v.contentId, sc.code, v.title, v.releaseDate, v.posterUrl)
            FROM Video v JOIN v.content c JOIN c.subcategory sc
            WHERE v.contentId IN (
                SELECT r.sourceContentId FROM ContentRelation r
                WHERE r.targetContentId = :songContentId AND r.relationType = 'OST_OF')
            ORDER BY v.releaseDate DESC, v.contentId ASC
            """)
    List<OstVideoRow> findOstVideos(@Param("songContentId") Integer songContentId);

    // 여러 곡이 OST 로 나온 영상을 한 번에 (곡마다 최근 작품 먼저). 챗봇 곡 결과에 어느 작품 OST 인지 붙일 때 씀
    @Query("""
            SELECT new com.init.kwave.song.repository.SongOstVideoRow(
                r.targetContentId, v.contentId, sc.code, v.title, v.releaseDate, v.posterUrl)
            FROM ContentRelation r
            JOIN Video v ON v.contentId = r.sourceContentId
            JOIN v.content c JOIN c.subcategory sc
            WHERE r.targetContentId IN :songContentIds AND r.relationType = 'OST_OF'
            ORDER BY r.targetContentId ASC, v.releaseDate DESC, v.contentId ASC
            """)
    List<SongOstVideoRow> findOstVideosOfSongs(@Param("songContentIds") Collection<Integer> songContentIds);

    // 같은 가수가 부른 다른 OST 곡과 그 영상 (지금 곡 제외, 최근 작품 먼저, pageable 로 개수 제한)
    @Query("""
            SELECT new com.init.kwave.song.repository.ArtistOstRow(
                s.songId, sct.contentId, s.title, s.albumImgUrl,
                v.contentId, sc.code, v.title, v.releaseDate, v.posterUrl)
            FROM Song s JOIN s.content sct
            JOIN ContentRelation r ON r.targetContentId = sct.contentId AND r.relationType = 'OST_OF'
            JOIN Video v ON v.contentId = r.sourceContentId
            JOIN v.content c JOIN c.subcategory sc
            WHERE s.artist.artistId = :artistId AND s.songId <> :songId
            ORDER BY v.releaseDate DESC, s.songId ASC
            """)
    List<ArtistOstRow> findArtistOsts(@Param("artistId") Integer artistId, @Param("songId") Integer songId, Pageable pageable);
}
