package com.init.kwave.food.repository;

import com.init.kwave.food.entity.Food;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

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
}
