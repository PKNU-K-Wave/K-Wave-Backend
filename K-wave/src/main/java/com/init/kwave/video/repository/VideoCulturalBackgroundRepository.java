package com.init.kwave.video.repository;

import com.init.kwave.video.entity.VideoCulturalBackground;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface VideoCulturalBackgroundRepository
        extends JpaRepository<VideoCulturalBackground, VideoCulturalBackground.PK> {

    Optional<VideoCulturalBackground> findByContentIdAndLanguage(Integer contentId, String language);

    boolean existsByContentIdAndLanguage(Integer contentId, String language);
}
