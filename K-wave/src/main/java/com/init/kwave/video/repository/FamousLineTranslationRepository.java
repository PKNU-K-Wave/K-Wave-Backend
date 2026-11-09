package com.init.kwave.video.repository;

import com.init.kwave.video.entity.FamousLineTranslation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FamousLineTranslationRepository
        extends JpaRepository<FamousLineTranslation, FamousLineTranslation.PK> {

    List<FamousLineTranslation> findByLineIdInAndLanguage(List<Integer> lineIds, String language);

    Optional<FamousLineTranslation> findByLineIdAndLanguage(Integer lineId, String language);
}
