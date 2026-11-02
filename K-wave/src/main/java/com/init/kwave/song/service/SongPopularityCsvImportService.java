package com.init.kwave.song.service;

import com.init.kwave.content.dto.PopularityImportResult;
import com.init.kwave.content.service.PopularityCsvReader;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;

@Slf4j
@Service
@RequiredArgsConstructor
public class SongPopularityCsvImportService {

    private final SongRepository songRepository;

    // 곡 인기 지표 CSV(music_id, listeners)로 곡마다 Last.fm 청취자 수를 넣는다.
    // CSV 에 없는 곡은 비워서, 다시 수집한 CSV 로 재적재하면 그 결과와 똑같아지게 한다
    @Transactional
    public PopularityImportResult importPopularityCsv(Path csvPath) {
        PopularityCsvReader.Rows rows = PopularityCsvReader.read(csvPath, "music_id", "listeners");

        int updated = 0;
        int cleared = 0;
        for (Song song : songRepository.findAll()) {
            Integer listeners = rows.listeners().get(song.getExternalMusicId());
            if (listeners != null) {
                updated++;
            } else if (song.getLastfmListeners() != null) {
                cleared++;
            }
            song.updateLastfmListeners(listeners);
        }

        PopularityImportResult result = new PopularityImportResult(
                rows.totalRows(), updated, cleared, rows.invalidRows(), rows.listeners().size() - updated);
        log.info("곡 인기 지표 적재 완료: {}", result);
        return result;
    }
}
