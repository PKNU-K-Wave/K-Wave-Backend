package com.init.kwave.foodscene.repository;

import com.init.kwave.foodscene.entity.FoodSceneTranslation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface FoodSceneTranslationRepository extends JpaRepository<FoodSceneTranslation, FoodSceneTranslation.Key> {

    List<FoodSceneTranslation> findByRelationIdInAndLanguage(Collection<Integer> relationIds, String language);
}
