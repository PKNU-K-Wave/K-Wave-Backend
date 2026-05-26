package com.init.kwave.content.repository;

import com.init.kwave.content.entity.CategoryTranslation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CategoryTranslationRepository
        extends JpaRepository<CategoryTranslation, CategoryTranslation.PK> {

    Optional<CategoryTranslation> findByCategoryIdAndLanguage(Integer categoryId, String language);
}
