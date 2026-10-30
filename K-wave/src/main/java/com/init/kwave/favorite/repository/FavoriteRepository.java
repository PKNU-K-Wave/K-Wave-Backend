package com.init.kwave.favorite.repository;

import com.init.kwave.favorite.entity.Favorite;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FavoriteRepository extends JpaRepository<Favorite, Favorite.PK> {

    void deleteByUserIdAndContentId(Integer userId, Integer contentId);

    Page<Favorite> findByUserIdOrderByCreatedAtDesc(Integer userId, Pageable pageable);

    // 개인화 추천의 취향 계산용 (사용자 찜 전체)
    List<Favorite> findByUserId(Integer userId);
}
