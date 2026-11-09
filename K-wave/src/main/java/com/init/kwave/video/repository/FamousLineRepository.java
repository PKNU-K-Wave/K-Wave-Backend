package com.init.kwave.video.repository;

import com.init.kwave.video.entity.FamousLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FamousLineRepository extends JpaRepository<FamousLine, Integer> {

    // 작품 상세에서 1번, 2번 순서대로 보여 준다
    List<FamousLine> findByContentIdOrderByLineOrder(Integer contentId);

    Optional<FamousLine> findByContentIdAndLineOrder(Integer contentId, Integer lineOrder);
}
