package com.init.kwave.video.repository;

import com.init.kwave.video.entity.DirectorTranslation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface DirectorTranslationRepository extends JpaRepository<DirectorTranslation, DirectorTranslation.Key> {

    List<DirectorTranslation> findByTmdbPersonIdInAndLanguage(Collection<Long> tmdbPersonIds, String language);
}
