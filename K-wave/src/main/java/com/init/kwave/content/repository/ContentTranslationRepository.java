package com.init.kwave.content.repository;

import com.init.kwave.content.entity.ContentTranslation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ContentTranslationRepository
        extends JpaRepository<ContentTranslation, ContentTranslation.PK> {

    Optional<ContentTranslation> findByContentIdAndLanguage(Integer contentId, String language);

    List<ContentTranslation> findByContentIdInAndLanguage(List<Integer> contentIds, String language);
}
