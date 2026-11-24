package com.init.kwave.video.repository;

import com.init.kwave.video.entity.CharacterNameTranslation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface CharacterNameTranslationRepository extends JpaRepository<CharacterNameTranslation, String> {

    List<CharacterNameTranslation> findByNameKoIn(Collection<String> nameKos);
}
