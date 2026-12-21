package com.init.kwave.filming.repository;

import com.init.kwave.filming.entity.FilmingLocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FilmingLocationRepository extends JpaRepository<FilmingLocation, Integer> {

    List<FilmingLocation> findByContentIdOrderBySortOrderAsc(Integer contentId);
}
