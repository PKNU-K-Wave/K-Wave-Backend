package com.init.kwave.food.repository;

import com.init.kwave.food.entity.FoodCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FoodCategoryRepository extends JpaRepository<FoodCategory, String> {

    List<FoodCategory> findAllByOrderBySortOrderAsc();
}
