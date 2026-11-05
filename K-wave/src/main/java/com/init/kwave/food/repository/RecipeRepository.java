package com.init.kwave.food.repository;

import com.init.kwave.food.entity.Recipe;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;

public interface RecipeRepository extends JpaRepository<Recipe, Integer>, JpaSpecificationExecutor<Recipe> {

    // 대표 음식에 연결된 레시피 (음식 상세의 레시피 목록)
    List<Recipe> findByFood_ContentIdOrderByRecipeIdAsc(Integer foodContentId);

    // 조건(Specification) 조합 + 목록 페이지 조회. 연결된 음식을 함께 로드한다 (N+1 방지)
    @Override
    @EntityGraph(attributePaths = {"food"})
    Page<Recipe> findAll(Specification<Recipe> spec, Pageable pageable);
}
