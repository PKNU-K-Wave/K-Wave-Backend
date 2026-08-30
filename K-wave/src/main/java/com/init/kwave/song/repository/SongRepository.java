package com.init.kwave.song.repository;

import com.init.kwave.song.entity.Song;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SongRepository extends JpaRepository<Song, Integer> {

    List<Song> findByArtistArtistId(Integer artistId);

    boolean existsByExternalMusicId(String externalMusicId);
}