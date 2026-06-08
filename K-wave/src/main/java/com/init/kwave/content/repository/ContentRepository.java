package com.init.kwave.content.repository;

import com.init.kwave.content.entity.Content;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ContentRepository extends JpaRepository<Content, Integer> {

    List<Content> findBySubcategory_SubcategoryId(Integer subcategoryId);

    Optional<Content> findByTmdbId(Long tmdbId);
}
