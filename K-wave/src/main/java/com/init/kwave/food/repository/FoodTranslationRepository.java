package com.init.kwave.food.repository;

import com.init.kwave.food.entity.FoodTranslation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface FoodTranslationRepository extends JpaRepository<FoodTranslation, FoodTranslation.PK> {

    Optional<FoodTranslation> findByContentIdAndLanguage(Integer contentId, String language);

    List<FoodTranslation> findByContentIdInAndLanguageIn(Collection<Integer> contentIds, Collection<String> languages);
}
