package com.init.kwave.food.repository;

import com.init.kwave.food.entity.RecipeStepTranslation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RecipeStepTranslationRepository extends JpaRepository<RecipeStepTranslation, RecipeStepTranslation.Key> {

    List<RecipeStepTranslation> findByRecipeIdAndLanguage(Integer recipeId, String language);
}
