package com.init.kwave.artist.service;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.dto.TitleTranslationImportResult;
import com.init.kwave.content.service.TitleTranslationCsvImporter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ArtistNameTranslationCsvImportService {

    private final ArtistRepository artistRepository;
    private final TitleTranslationCsvImporter titleTranslationCsvImporter;

    // 아티스트 이름 번역 CSV(artist_id, language, name)를 읽어 en/zh/ja 이름을 넣거나 새 값으로 바꾼다
    @Transactional
    public TitleTranslationImportResult importTranslationCsv(Path csvPath) {
        Map<String, Integer> contentIds = artistRepository.findAll().stream()
                .collect(Collectors.toMap(Artist::getExternalArtistId, a -> a.getContent().getContentId()));

        TitleTranslationImportResult result =
                titleTranslationCsvImporter.importCsv(csvPath, "artist_id", "name", contentIds);
        log.info("아티스트 이름 번역 적재 완료: {}", result);
        return result;
    }
}
