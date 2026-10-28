package com.init.kwave.favorite.repository;

import com.init.kwave.favorite.entity.Favorite;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FavoriteRepository extends JpaRepository<Favorite, Favorite.PK> {

    void deleteByUserIdAndContentId(Integer userId, Integer contentId);

    Page<Favorite> findByUserIdOrderByCreatedAtDesc(Integer userId, Pageable pageable);
}
