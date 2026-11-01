package com.init.kwave.song.service;

import com.init.kwave.content.dto.TitleTranslationImportResult;
import com.init.kwave.content.service.TitleTranslationCsvImporter;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.song.repository.SongRepository.MusicIdContentId;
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
public class SongTranslationCsvImportService {

    private final SongRepository songRepository;
    private final TitleTranslationCsvImporter titleTranslationCsvImporter;

    // 곡 제목 번역 CSV(music_id, language, title)를 읽어 en/zh/ja 제목을 넣거나 새 값으로 바꾼다
    @Transactional
    public TitleTranslationImportResult importTranslationCsv(Path csvPath) {
        Map<String, Integer> contentIds = songRepository.findAllMusicIdContentIds().stream()
                .collect(Collectors.toMap(MusicIdContentId::getExternalMusicId, MusicIdContentId::getContentId));

        TitleTranslationImportResult result =
                titleTranslationCsvImporter.importCsv(csvPath, "music_id", "title", contentIds);
        log.info("곡 제목 번역 적재 완료: {}", result);
        return result;
    }
}
