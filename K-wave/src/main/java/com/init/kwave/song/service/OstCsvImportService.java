package com.init.kwave.song.service;

import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.ContentRelation;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRelationRepository;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.content.repository.SubcategoryRepository;
import com.init.kwave.song.dto.OstImportResult;
import com.init.kwave.song.entity.Song;
import com.init.kwave.song.repository.SongRepository;
import com.init.kwave.video.repository.VideoRepository;
import com.opencsv.CSVReaderHeaderAware;
import com.opencsv.exceptions.CsvValidationException;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class OstCsvImportService {

    static final String RELATION_TYPE = "OST_OF";

    private enum Outcome { CREATED, SKIPPED_EXISTING, SKIPPED_NO_VIDEO, SKIPPED_NO_ARTIST, SKIPPED_INVALID }

    // 한 번의 적재 동안 재사용하는 조회 캐시와 집계
    private static final class ImportContext {
        private final Subcategory songSubcategory;
        private final Map<String, Artist> artistsByExternalId = new HashMap<>();
        private final Set<String> existingRelations = new HashSet<>();
        private int relationsCreated;

        private ImportContext(Subcategory songSubcategory) {
            this.songSubcategory = songSubcategory;
        }
    }

    private final SongRepository songRepository;
    private final ArtistRepository artistRepository;
    private final ContentRepository contentRepository;
    private final ContentRelationRepository contentRelationRepository;
    private final SubcategoryRepository subcategoryRepository;
    private final VideoRepository videoRepository;

    // OST CSV 를 읽어 곡(song)으로 저장하고 영상과 OST_OF 관계로 연결한다. 이미 있는 곡·관계는 건너뛴다
    @Transactional
    public OstImportResult importOstCsv(Path csvPath) {
        ImportContext context = createContext();
        Map<Outcome, Integer> counts = new EnumMap<>(Outcome.class);
        int totalProcessed = 0;

        try (BufferedReader br = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            skipBom(br);
            try (CSVReaderHeaderAware csvReader = new CSVReaderHeaderAware(br)) {
                Map<String, String> row;
                while ((row = csvReader.readMap()) != null) {
                    totalProcessed++;
                    counts.merge(importRow(row, context), 1, Integer::sum);
                }
            }
        } catch (IOException | CsvValidationException e) {
            throw new IllegalArgumentException("CSV 읽기 실패: " + csvPath, e);
        }

        OstImportResult result = toResult(totalProcessed, counts, context);
        log.info("OST 적재 완료: {}", result);
        return result;
    }

    private ImportContext createContext() {
        Subcategory songSubcategory = subcategoryRepository.findByCode("SONG")
                .orElseThrow(() -> new EntityNotFoundException("SONG subcategory not found"));
        ImportContext context = new ImportContext(songSubcategory);
        artistRepository.findAll().forEach(a -> context.artistsByExternalId.put(a.getExternalArtistId(), a));
        contentRelationRepository.findByRelationType(RELATION_TYPE).forEach(r ->
                context.existingRelations.add(relationKey(r.getSourceContentId(), r.getTargetContentId())));
        return context;
    }

    // 한 행을 처리한다: 영상 확인 → 이미 있는 곡이면 관계만 보강 → 아티스트 확인 → 곡 생성과 관계 연결
    private Outcome importRow(Map<String, String> row, ImportContext context) {
        String musicId = trimToNull(row.get("music_id"));
        String title = trimToNull(row.get("title"));
        if (musicId == null || title == null) {
            return Outcome.SKIPPED_INVALID;
        }
        Optional<Integer> videoContentId = findVideoContentId(row.get("video_id"));
        if (videoContentId.isEmpty()) {
            return Outcome.SKIPPED_NO_VIDEO;
        }
        Optional<Song> existing = songRepository.findByExternalMusicId(musicId);
        if (existing.isPresent()) {
            linkIfMissing(videoContentId.get(), existing.get().getContent().getContentId(), context);
            return Outcome.SKIPPED_EXISTING;
        }
        Artist artist = context.artistsByExternalId.get(trimToNull(row.get("artist_id")));
        if (artist == null) {
            return Outcome.SKIPPED_NO_ARTIST;
        }
        Song song = createSong(row, musicId, title, artist, context);
        linkIfMissing(videoContentId.get(), song.getContent().getContentId(), context);
        return Outcome.CREATED;
    }

    private Song createSong(Map<String, String> row, String musicId, String title,
                            Artist artist, ImportContext context) {
        Content content = contentRepository.save(Content.builder()
                .subcategory(context.songSubcategory)
                .build());
        return songRepository.save(Song.builder()
                .content(content)
                .artist(artist)
                .title(title)
                .albumImgUrl(trimToNull(row.get("album_image")))
                .releaseDate(parseDate(row.get("release_date")))
                .externalMusicId(musicId)
                .itunesTrackId(trimToNull(row.get("itunes_track_id")))
                .genre(trimToNull(row.get("genre")))
                .trackSeconds(parseTrackSeconds(row.get("track_time")))
                .previewUrl(trimToNull(row.get("preview_url")))
                .build());
    }

    // 영상 → 곡 OST_OF 관계가 아직 없으면 만든다
    private void linkIfMissing(Integer videoContentId, Integer songContentId, ImportContext context) {
        if (!context.existingRelations.add(relationKey(videoContentId, songContentId))) {
            return;
        }
        contentRelationRepository.save(ContentRelation.builder()
                .sourceContentId(videoContentId)
                .targetContentId(songContentId)
                .relationType(RELATION_TYPE)
                .build());
        context.relationsCreated++;
    }

    // 영상 ID(TMDB ID)로 영상의 content_id 를 찾는다. 숫자가 아니거나 영상이 없으면 비어 있다
    private Optional<Integer> findVideoContentId(String rawTmdbId) {
        String trimmed = trimToNull(rawTmdbId);
        if (trimmed == null || !trimmed.chars().allMatch(Character::isDigit)) {
            return Optional.empty();
        }
        return contentRepository.findByTmdbId(Long.valueOf(trimmed))
                .map(Content::getContentId)
                .filter(videoRepository::existsById);
    }

    private OstImportResult toResult(int totalProcessed, Map<Outcome, Integer> counts, ImportContext context) {
        return new OstImportResult(
                totalProcessed,
                counts.getOrDefault(Outcome.CREATED, 0),
                context.relationsCreated,
                counts.getOrDefault(Outcome.SKIPPED_EXISTING, 0),
                counts.getOrDefault(Outcome.SKIPPED_NO_VIDEO, 0),
                counts.getOrDefault(Outcome.SKIPPED_NO_ARTIST, 0),
                counts.getOrDefault(Outcome.SKIPPED_INVALID, 0));
    }

    private static String relationKey(Integer sourceContentId, Integer targetContentId) {
        return sourceContentId + ":" + targetContentId;
    }

    private static LocalDate parseDate(String value) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            return null;
        }
        try {
            return LocalDate.parse(trimmed);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    // CSV track_time("3:37")을 초 단위로 변환한다. 형식이 다르면 null
    private static Integer parseTrackSeconds(String value) {
        String trimmed = trimToNull(value);
        if (trimmed == null) return null;
        String[] parts = trimmed.split(":");
        if (parts.length != 2) return null;
        try {
            int minutes = Integer.parseInt(parts[0].trim());
            int seconds = Integer.parseInt(parts[1].trim());
            return minutes * 60 + seconds;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void skipBom(BufferedReader br) throws IOException {
        br.mark(1);
        if (br.read() != 0xFEFF) {
            br.reset();
        }
    }
}
