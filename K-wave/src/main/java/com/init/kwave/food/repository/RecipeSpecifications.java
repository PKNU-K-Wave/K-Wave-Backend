package com.init.kwave.food.repository;

import com.init.kwave.food.entity.Recipe;
import org.springframework.data.jpa.domain.Specification;

// 레시피 목록 조회 조건을 필요한 것만 골라 조합할 수 있게 하는 Specification 모음
public final class RecipeSpecifications {

    private RecipeSpecifications() {
    }

    // 조건 없음(전체). 다른 조건을 and 로 이어 붙이는 시작점
    public static Specification<Recipe> all() {
        return (root, query, cb) -> cb.conjunction();
    }

    // 대표 음식(content_id)에 연결된 레시피
    public static Specification<Recipe> ofFood(Integer foodContentId) {
        return (root, query, cb) -> cb.equal(root.get("food").get("contentId"), foodContentId);
    }

    public static Specification<Recipe> dishType(String label) {
        return (root, query, cb) -> cb.equal(root.get("dishType"), label);
    }

    public static Specification<Recipe> cookingMethod(String label) {
        return (root, query, cb) -> cb.equal(root.get("cookingMethod"), label);
    }
}
