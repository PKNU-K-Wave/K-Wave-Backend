package com.init.kwave.video.repository;

import com.init.kwave.song.entity.Song;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

// 영상에 OST_OF 관계로 연결된 곡을 읽는다 (읽기 전용 조회, 가수·콘텐츠를 함께 로드해 N+1 방지)
public interface VideoOstRepository extends JpaRepository<Song, Integer> {

    @Query(value = """
            SELECT s FROM Song s
            JOIN FETCH s.artist
            JOIN FETCH s.content
            WHERE s.content.contentId IN (
                SELECT r.targetContentId FROM ContentRelation r
                WHERE r.sourceContentId = :videoContentId AND r.relationType = 'OST_OF')
            ORDER BY s.releaseDate ASC, s.songId ASC
            """,
            countQuery = """
            SELECT COUNT(r) FROM ContentRelation r
            WHERE r.sourceContentId = :videoContentId AND r.relationType = 'OST_OF'
            """)
    Page<Song> findOstsByVideoContentId(@Param("videoContentId") Integer videoContentId, Pageable pageable);
}
