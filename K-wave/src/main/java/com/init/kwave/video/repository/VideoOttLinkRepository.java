package com.init.kwave.video.repository;

import com.init.kwave.video.entity.VideoOttLink;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VideoOttLinkRepository extends JpaRepository<VideoOttLink, VideoOttLink.Key> {

    // 작품 하나의 OTT 바로가기 (OTT 이름 순)
    List<VideoOttLink> findByContentIdOrderByProvider(Integer contentId);
}
