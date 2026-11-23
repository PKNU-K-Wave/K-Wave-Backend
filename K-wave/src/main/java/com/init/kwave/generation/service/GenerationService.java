package com.init.kwave.generation.service;

import com.init.kwave.artist.dto.ArtistResponse;
import com.init.kwave.artist.service.ArtistService;
import com.init.kwave.generation.Generation;
import com.init.kwave.generation.dto.GenerationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GenerationService {

    private final ArtistService artistService;

    /** 1~5세대를 시대순으로, 각 세대의 소개와 인기순 대표 아티스트 limit 팀까지 **/
    public List<GenerationResponse> getGenerations(int limit, String language) {
        return Arrays.stream(Generation.values())
                .map(generation -> toResponse(generation, limit, language))
                .toList();
    }

    private GenerationResponse toResponse(Generation generation, int limit, String language) {
        Page<ArtistResponse> artists = artistService.getPopularArtistsOfGeneration(generation.code(), limit, language);
        return new GenerationResponse(
                generation.code(),
                generation.displayName(language),
                generation.startYear(),
                generation.endYear(),
                generation.period(),
                generation.description(language),
                artists.getTotalElements(),
                artists.getContent());
    }
}
