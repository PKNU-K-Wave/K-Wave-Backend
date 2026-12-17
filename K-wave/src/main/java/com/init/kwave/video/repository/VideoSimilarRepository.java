package com.init.kwave.video.repository;

import com.init.kwave.video.entity.VideoSimilar;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VideoSimilarRepository extends JpaRepository<VideoSimilar, VideoSimilar.Key> {

    // 기준 작품과 비슷한 작품 (드라마·영화 섞어 비슷한 순)
    List<VideoSimilar> findByContentIdOrderByScoreDescSimilarContentIdAsc(Integer contentId);
}
