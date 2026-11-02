package com.init.kwave.artist.service;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.dto.PopularityImportResult;
import com.init.kwave.content.service.PopularityCsvReader;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;

@Slf4j
@Service
@RequiredArgsConstructor
public class ArtistPopularityCsvImportService {

    private final ArtistRepository artistRepository;

    // 아티스트 인기 지표 CSV(artist_id, top5_listeners)로 아티스트마다 상위 5곡 평균 청취자 수를 넣는다.
    // CSV 에 없는 아티스트는 비워서, 다시 수집한 CSV 로 재적재하면 그 결과와 똑같아지게 한다
    @Transactional
    public PopularityImportResult importPopularityCsv(Path csvPath) {
        PopularityCsvReader.Rows rows = PopularityCsvReader.read(csvPath, "artist_id", "top5_listeners");

        int updated = 0;
        int cleared = 0;
        for (Artist artist : artistRepository.findAll()) {
            Integer listeners = rows.listeners().get(artist.getExternalArtistId());
            if (listeners != null) {
                updated++;
            } else if (artist.getLastfmListeners() != null) {
                cleared++;
            }
            artist.updateLastfmListeners(listeners);
        }

        PopularityImportResult result = new PopularityImportResult(
                rows.totalRows(), updated, cleared, rows.invalidRows(), rows.listeners().size() - updated);
        log.info("아티스트 인기 지표 적재 완료: {}", result);
        return result;
    }
}
