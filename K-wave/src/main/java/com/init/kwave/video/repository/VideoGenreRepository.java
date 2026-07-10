package com.init.kwave.video.repository;

import com.init.kwave.video.entity.VideoGenre;
import org.springframework.data.jpa.repository.JpaRepository;

// 2. 중간 매핑 테이블 저장을 위한 레포지토리
public interface VideoGenreRepository extends JpaRepository<VideoGenre, VideoGenre.PK> {
}
