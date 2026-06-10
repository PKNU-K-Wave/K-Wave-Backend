package com.init.kwave.artist.repository;

import com.init.kwave.artist.entity.Artist;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ArtistRepository extends JpaRepository<Artist, Integer> {
    boolean existsByName(String name);

    boolean existsByExternalArtistId(String externalArtistId);

    Optional<Artist> findByExternalArtistId(String externalArtistId);
}