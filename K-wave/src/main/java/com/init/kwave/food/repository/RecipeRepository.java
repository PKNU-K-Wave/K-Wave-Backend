package com.init.kwave.food.repository;

import com.init.kwave.food.entity.Recipe;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface RecipeRepository extends JpaRepository<Recipe, Integer>, JpaSpecificationExecutor<Recipe> {

    // 대표 음식에 연결된 레시피 (음식 상세의 레시피 목록)
    List<Recipe> findByFood_ContentIdOrderByRecipeIdAsc(Integer foodContentId);

    // 조건(Specification) 조합 + 목록 페이지 조회. 연결된 음식을 함께 로드한다 (N+1 방지)
    @Override
    @EntityGraph(attributePaths = {"food"})
    Page<Recipe> findAll(Specification<Recipe> spec, Pageable pageable);

    // 번역 적재용: 식품안전나라 레시피 번호 → recipe_id
    @Query("select r.externalRecipeId as externalRecipeId, r.recipeId as recipeId from Recipe r")
    List<RecipeIdRow> findAllIds();

    // 번역 적재용: 모든 조리 단계의 (recipe_id, 순번). 레시피마다 단계를 따로 읽지 않게 한 번에
    @Query("select s.recipe.recipeId as recipeId, s.stepOrder as stepOrder from RecipeStep s")
    List<RecipeStepRow> findAllStepOrders();

    interface RecipeIdRow {
        String getExternalRecipeId();

        Integer getRecipeId();
    }

    interface RecipeStepRow {
        Integer getRecipeId();

        Integer getStepOrder();
    }
}
