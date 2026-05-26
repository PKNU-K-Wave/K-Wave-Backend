package com.init.kwave.content.repository;

import com.init.kwave.content.entity.Subcategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SubcategoryRepository extends JpaRepository<Subcategory, Integer> {

    List<Subcategory> findByCategory_CategoryId(Integer categoryId);
}
