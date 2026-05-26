package com.init.kwave.content.repository;

import com.init.kwave.content.entity.SubcategoryTranslation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SubcategoryTranslationRepository
        extends JpaRepository<SubcategoryTranslation, SubcategoryTranslation.PK> {

    Optional<SubcategoryTranslation> findBySubcategoryIdAndLanguage(Integer subcategoryId, String language);
}
