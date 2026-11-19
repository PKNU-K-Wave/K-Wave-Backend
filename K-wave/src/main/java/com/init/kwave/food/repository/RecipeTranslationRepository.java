package com.init.kwave.food.repository;

import com.init.kwave.food.entity.RecipeTranslation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RecipeTranslationRepository extends JpaRepository<RecipeTranslation, RecipeTranslation.Key> {

    List<RecipeTranslation> findByRecipeIdInAndLanguage(Collection<Integer> recipeIds, String language);

    Optional<RecipeTranslation> findByRecipeIdAndLanguage(Integer recipeId, String language);
}
