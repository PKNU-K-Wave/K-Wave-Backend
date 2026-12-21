package com.init.kwave.filming.repository;

import com.init.kwave.filming.entity.FilmingLocationTranslation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface FilmingLocationTranslationRepository
        extends JpaRepository<FilmingLocationTranslation, FilmingLocationTranslation.Key> {

    List<FilmingLocationTranslation> findByLocationIdInAndLanguage(Collection<Integer> locationIds, String language);

    // 지우는 촬영지의 번역 (MySQL 은 FK ON DELETE CASCADE 로도 지워지지만, 엔티티 연관이 없어 먼저 지운다)
    @Modifying
    @Query("delete from FilmingLocationTranslation t where t.locationId in :locationIds")
    int deleteByLocationIds(@Param("locationIds") Collection<Integer> locationIds);
}
