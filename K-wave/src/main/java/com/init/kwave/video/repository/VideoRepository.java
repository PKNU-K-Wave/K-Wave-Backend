package com.init.kwave.video.repository;

import com.init.kwave.video.entity.Video;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VideoRepository extends JpaRepository<Video, Integer> {

    // Video -> Content -> Subcategory -> Code 순서로 필드명을 이어 붙인 메서드
    List<Video> findByContentSubcategoryCode(String code);
}
