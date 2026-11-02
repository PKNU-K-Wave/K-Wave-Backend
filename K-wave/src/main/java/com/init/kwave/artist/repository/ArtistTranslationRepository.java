package com.init.kwave.artist.repository;

import com.init.kwave.artist.entity.ArtistTranslation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ArtistTranslationRepository extends JpaRepository<ArtistTranslation, ArtistTranslation.PK> {

    Optional<ArtistTranslation> findByArtistIdAndLanguage(Integer artistId, String language);
}
