package com.init.kwave.video.repository;

import com.init.kwave.video.entity.Genre;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

// 1. Genre 존재 여부 및 조회를 위한 레포지토리
public interface GenreRepository extends JpaRepository<Genre, Long> {
    Optional<Genre> findByName(String name);
}
