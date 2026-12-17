package com.init.kwave.food.repository;

import com.init.kwave.food.entity.Food;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

// 음식 목록 조회 조건을 필요한 것만 골라 조합할 수 있게 하는 Specification 모음
public final class FoodSpecifications {

    private FoodSpecifications() {
    }

    // 조건 없음(전체). 다른 조건을 and 로 이어 붙이는 시작점
    public static Specification<Food> all() {
        return (root, query, cb) -> cb.conjunction();
    }

    public static Specification<Food> inCategory(String categoryCode) {
        return (root, query, cb) -> cb.equal(root.get("category").get("code"), categoryCode);
    }

    public static Specification<Food> vegetarian() {
        return (root, query, cb) -> cb.isTrue(root.get("isVegetarian"));
    }

    // 맵기 범위 (min·max 중 null 은 열린 쪽). 맵기 정보가 없는 음식은 매운지 모르니 뺀다
    public static Specification<Food> spiceBetween(Integer min, Integer max) {
        return (root, query, cb) -> {
            Path<Integer> spice = root.get("spiceLevel");
            Predicate predicate = cb.isNotNull(spice);
            if (min != null) {
                predicate = cb.and(predicate, cb.greaterThanOrEqualTo(spice, min));
            }
            if (max != null) {
                predicate = cb.and(predicate, cb.lessThanOrEqualTo(spice, max));
            }
            return predicate;
        };
    }

    // 해당 재료(containsPork 등 boolean 필드)가 들어가지 않은 음식
    public static Specification<Food> without(String field) {
        return (root, query, cb) -> cb.isFalse(root.get(field));
    }
}
