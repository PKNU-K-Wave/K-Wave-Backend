package com.init.kwave.video.repository;

import com.init.kwave.video.entity.FamousLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FamousLineRepository extends JpaRepository<FamousLine, Integer> {

    List<FamousLine> findByContentId(Integer contentId);
}
