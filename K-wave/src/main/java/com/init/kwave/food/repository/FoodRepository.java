package com.init.kwave.food.repository;

import com.init.kwave.food.entity.Food;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface FoodRepository extends JpaRepository<Food, Integer>, JpaSpecificationExecutor<Food> {

    Optional<Food> findByExternalFoodId(String externalFoodId);

    // 조건(Specification) 조합 + 목록 페이지 조회. 분류를 함께 로드한다 (N+1 방지)
    @Override
    @EntityGraph(attributePaths = {"category"})
    Page<Food> findAll(Specification<Food> spec, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"category"})
    Optional<Food> findById(Integer contentId);

    // 음식 전체를 분류와 함께 (개인화 추천 후보용, 200종 규모)
    @EntityGraph(attributePaths = {"category"})
    List<Food> findAllByOrderByContentIdAsc();

    // 분류별 음식 수 (분류 목록 API 용)
    @Query("SELECT f.category.code AS code, COUNT(f) AS count FROM Food f GROUP BY f.category.code")
    List<CategoryCount> countByCategory();

    interface CategoryCount {
        String getCode();

        Long getCount();
    }
}
