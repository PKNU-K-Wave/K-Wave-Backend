package com.init.kwave.video.repository;

import com.init.kwave.video.entity.VideoActor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VideoActorRepository extends JpaRepository<VideoActor, VideoActor.PK> {

    List<VideoActor> findByContentId(Integer contentId);
}
