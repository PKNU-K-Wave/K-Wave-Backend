package com.init.kwave.video.service;

import com.init.kwave.content.entity.Content;
import com.init.kwave.content.entity.ContentTranslation;
import com.init.kwave.content.entity.Subcategory;
import com.init.kwave.content.repository.ContentRepository;
import com.init.kwave.content.repository.ContentTranslationRepository;
import com.init.kwave.content.repository.SubcategoryRepository;
import com.init.kwave.video.dto.VideoBulkImportResult;
import com.init.kwave.video.dto.VideoCsvImportResult;
import com.init.kwave.video.entity.Actor;
import com.init.kwave.video.entity.Genre;
import com.init.kwave.video.entity.Video;
import com.init.kwave.video.entity.VideoActor;
import com.init.kwave.video.entity.VideoGenre;
import com.init.kwave.video.repository.ActorRepository;
import com.init.kwave.video.repository.GenreRepository;
import com.init.kwave.video.repository.VideoActorRepository;
import com.init.kwave.video.repository.VideoGenreRepository;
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
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class VideoCsvImportService {

    private static final String DEFAULT_LANGUAGE = "ko";

    private final ContentRepository contentRepository;
    private final SubcategoryRepository subcategoryRepository;
    private final VideoRepository videoRepository;
    private final ContentTranslationRepository contentTranslationRepository;
    private final GenreRepository genreRepository;
    private final VideoGenreRepository videoGenreRepository;
    private final ActorRepository actorRepository;
    private final VideoActorRepository videoActorRepository;

    @Transactional
    public VideoCsvImportResult importFirstBaseCsv(Path csvPath) {
        // 테스트용 1건만 일단 적재
        VideoBaseCsvRow row = readFirstRow(csvPath);

        contentRepository.findByTmdbId(row.tmdbId())
                .ifPresent(content -> {
                    throw new IllegalStateException("Already imported content tmdbId=" + row.tmdbId());
                });

        Subcategory subcategory = subcategoryRepository.findByCode(row.subcategoryCode())
                .orElseThrow(() -> new EntityNotFoundException(
                        "Subcategory not found: " + row.subcategoryCode()));

        Content content = contentRepository.save(Content.builder()
                .subcategory(subcategory)
                .tmdbId(row.tmdbId())
                .build());

        // 나중에 장르 매핑에 써야 하므로 변수로 받음
        Video video = videoRepository.save(Video.builder()
                .content(content)
                .title(row.title())
                .releaseDate(row.releaseDate())
                .director(row.director())
                .posterUrl(row.posterUrl())
                .build());

        contentTranslationRepository.save(ContentTranslation.builder()
                .contentId(content.getContentId())
                .language(DEFAULT_LANGUAGE)
                .title(row.title())
                .description(row.description())
                .build());

        // ================= [3단계: 장르 및 비디오_장르 저장 로직 추가] =================
        if (row.rawGenre() != null && !row.rawGenre().isBlank()) {
            String[] genreNames = row.rawGenre().split(",");

            for (String name : genreNames) {
                String cleanGenreName = name.trim();
                if (cleanGenreName.isEmpty()) continue;

                // 1. Genre 마스터 테이블 검증
                Genre genre = genreRepository.findByName(cleanGenreName)
                        .orElseGet(() -> genreRepository.save(
                                Genre.builder()
                                        .name(cleanGenreName)
                                        .build()
                        ));

                // 2. [수정 완료] 엔티티 스펙에 맞춰 객체가 아닌 각 엔티티의 ID 숫자를 주입합니다.
                videoGenreRepository.save(VideoGenre.builder()
                        .contentId(video.getContentId()) // Video가 들고 있는 고유 content_id (Integer)
                        .genreId(genre.getGenreId())     // Genre가 들고 있는 고유 genre_id (Integer)
                        .build());
            }
        }
        // TODO: Save actor and video_actor rows after cast mapping rules are finalized.

        return new VideoCsvImportResult(
                content.getContentId(),
                row.tmdbId(),
                row.subcategoryCode(),
                row.title()
        );
    }

    // CSV 전체 행을 적재한다 (video + actor + video_actor)
    @Transactional
    public VideoBulkImportResult importAllBaseCsv(Path csvPath) {
        int totalProcessed = 0;
        int imported = 0;
        int skipped = 0;
        int actorsCreated = 0;
        int videoActorsLinked = 0;

        Map<String, Genre> genreCache = new HashMap<>();
        genreRepository.findAll().forEach(g -> genreCache.put(g.getName(), g));

        Map<Long, Actor> actorCache = new HashMap<>();
        Map<String, Subcategory> subcategoryCache = new HashMap<>();

        try (BufferedReader br = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            skipBom(br);

            try (CSVReaderHeaderAware csvReader = new CSVReaderHeaderAware(br)) {
                Map<String, String> row;
                while ((row = csvReader.readMap()) != null) {
                    totalProcessed++;

                    Long tmdbId = parseLong(required(row, "ID"));

                    if (contentRepository.findByTmdbId(tmdbId).isPresent()) {
                        skipped++;
                        continue;
                    }

                    String subcategoryCode = toSubcategoryCode(required(row, "세부유형"));
                    Subcategory subcategory = subcategoryCache.computeIfAbsent(subcategoryCode,
                            code -> subcategoryRepository.findByCode(code)
                                    .orElseThrow(() -> new EntityNotFoundException("Subcategory not found: " + code)));

                    Content content = contentRepository.save(Content.builder()
                            .subcategory(subcategory)
                            .tmdbId(tmdbId)
                            .build());

                    Video video = videoRepository.save(Video.builder()
                            .content(content)
                            .title(required(row, "제목"))
                            .releaseDate(parseDate(row.get("개봉_방영일")))
                            .director(emptyToNull(row.get("감독_이름")))
                            .directorTmdbId(parseOptionalLong(row.get("감독_ID")))
                            .posterUrl(emptyToNull(row.get("포스터")))
                            .voteCount(parseInteger(emptyToNull(row.get("투표수"))))
                            .voteAverage(parseBigDecimal(emptyToNull(row.get("점수"))))
                            .seasonCount(parseInteger(emptyToNull(row.get("시즌수"))))
                            .totalEpisodes(parseInteger(emptyToNull(row.get("총에피소드수"))))
                            .seasonInfo(emptyToNull(row.get("시즌정보")))
                            .build());

                    contentTranslationRepository.save(ContentTranslation.builder()
                            .contentId(content.getContentId())
                            .language(DEFAULT_LANGUAGE)
                            .title(required(row, "제목"))
                            .description(emptyToNull(row.get("개요")))
                            .build());

                    String rawGenre = emptyToNull(row.get("장르"));
                    if (rawGenre != null) {
                        for (String name : rawGenre.split(",")) {
                            String cleanName = name.trim();
                            if (cleanName.isEmpty()) continue;

                            Genre genre = genreCache.computeIfAbsent(cleanName,
                                    n -> genreRepository.save(Genre.builder().name(n).build()));

                            videoGenreRepository.save(VideoGenre.builder()
                                    .contentId(video.getContentId())
                                    .genreId(genre.getGenreId())
                                    .build());
                        }
                    }

                    for (int i = 1; i <= 5; i++) {
                        String actorName = emptyToNull(row.get("배우" + i + "_이름"));
                        if (actorName == null) continue;

                        String actorIdStr = emptyToNull(row.get("배우" + i + "_ID"));
                        Long tmdbPersonId = actorIdStr != null ? parseLong(actorIdStr) : null;
                        String profileUrl = emptyToNull(row.get("배우" + i + "_사진"));
                        String characterName = emptyToNull(row.get("배우" + i + "_배역"));

                        Actor actor;
                        if (tmdbPersonId != null && actorCache.containsKey(tmdbPersonId)) {
                            actor = actorCache.get(tmdbPersonId);
                        } else if (tmdbPersonId != null) {
                            actor = actorRepository.findByTmdbPersonId(tmdbPersonId).orElse(null);
                            if (actor == null) {
                                actor = actorRepository.save(Actor.builder()
                                        .tmdbPersonId(tmdbPersonId)
                                        .name(actorName)
                                        .profileUrl(profileUrl)
                                        .build());
                                actorsCreated++;
                            }
                            actorCache.put(tmdbPersonId, actor);
                        } else {
                            actor = actorRepository.save(Actor.builder()
                                    .name(actorName)
                                    .profileUrl(profileUrl)
                                    .build());
                            actorsCreated++;
                        }

                        videoActorRepository.save(VideoActor.builder()
                                .actorId(actor.getActorId())
                                .contentId(video.getContentId())
                                .characterName(characterName)
                                .castOrder(i)
                                .build());
                        videoActorsLinked++;
                    }

                    imported++;
                    if (imported % 200 == 0) {
                        log.info("적재 진행: {}/{}", imported, totalProcessed);
                    }
                }
            }
        } catch (IOException | CsvValidationException e) {
            throw new IllegalArgumentException("CSV 읽기 실패: " + csvPath, e);
        }

        log.info("적재 완료: 총 {}행, 성공 {}, 스킵 {}, 배우 신규 {}, 출연 연결 {}",
                totalProcessed, imported, skipped, actorsCreated, videoActorsLinked);

        return new VideoBulkImportResult(totalProcessed, imported, skipped, actorsCreated, videoActorsLinked);
    }

    private static void skipBom(BufferedReader br) throws IOException {
        br.mark(1);
        int firstChar = br.read();
        if (firstChar != 0xFEFF) {
            br.reset();
        }
    }

    private VideoBaseCsvRow readFirstRow(Path csvPath) {
        // 1. Files.newBufferedReader로 원본 Reader를 가져옴
        try (BufferedReader br = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {

            // 2. [핵심] UTF-8 BOM 유령 문자(\uFEFF)가 맨 첫 줄에 존재할 경우 건너뛰기
            br.mark(1);
            int firstChar = br.read();
            if (firstChar != 0xFEFF) {
                br.reset(); // BOM 문자가 아니라면 스트림을 다시 맨 앞으로 되돌림
            }

            // BOM이 제거된 깨끗한 상태의 Reader를 CSVReaderHeaderAware에 전달
            try (CSVReaderHeaderAware csvReader = new CSVReaderHeaderAware(br)) {
                Map<String, String> row = csvReader.readMap();

                if (row == null) {
                    throw new IllegalArgumentException("CSV has no data rows: " + csvPath);
                }

                log.info("정상 파싱된 헤더 목록 = {}", row.keySet());

                return new VideoBaseCsvRow(
                        parseLong(required(row, "ID")),
                        toSubcategoryCode(required(row, "세부유형")),
                        required(row, "제목"),
                        emptyToNull(row.get("개요")),
                        emptyToNull(row.get("포스터")),
                        parseDate(required(row, "개봉_방영일")),
                        emptyToNull(row.get("감독_이름")),
                        emptyToNull(row.get("장르")) // 장르 컬럼 추가 추출!
                );
            }
        } catch (IOException | CsvValidationException e) {
            throw new IllegalArgumentException("Failed to read CSV: " + csvPath, e);
        }
    }

    private static String required(Map<String, String> row, String column) {
        String value = emptyToNull(row.get(column));
        if (value == null) {
            throw new IllegalArgumentException("Required CSV column is blank: " + column);
        }
        return value;
    }

    private static String emptyToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static Long parseLong(String value) {
        return Long.valueOf(value);
    }

    // 숫자가 아니거나 비어 있으면 null
    private static Long parseOptionalLong(String value) {
        String trimmed = emptyToNull(value);
        if (trimmed == null || !trimmed.trim().chars().allMatch(Character::isDigit)) {
            return null;
        }
        return Long.valueOf(trimmed.trim());
    }

    private static Integer parseInteger(String value) {
        if (value == null) return null;
        return Integer.valueOf(value.trim());
    }

    private static BigDecimal parseBigDecimal(String value) {
        if (value == null) return null;
        return new BigDecimal(value.trim());
    }

    // 3. 날짜 파싱 안전장치 보완
    private static LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String cleanValue = value.trim();
        try {
            // 하이픈 포맷 분기 처리 (2026-06-08)
            if (cleanValue.contains("-")) {
                return LocalDate.parse(cleanValue, DateTimeFormatter.ofPattern("yyyy-MM-dd"));
            }
            // 슬래시 포맷 분기 처리 (2026/06/08)
            if (cleanValue.contains("/")) {
                return LocalDate.parse(cleanValue, DateTimeFormatter.ofPattern("yyyy/MM/dd"));
            }
            // 점 포맷 분기 처리 (2026.06.08)
            if (cleanValue.contains(".")) {
                return LocalDate.parse(cleanValue, DateTimeFormatter.ofPattern("yyyy.MM.dd"));
            }
            return LocalDate.parse(cleanValue);
        } catch (Exception e) {
            log.error("날짜 파싱에 실패했습니다 데이터: '{}', 표준 ISO 포맷으로 강제 변환을 시도합니다.", cleanValue);
            // 자릿수만 맞을 경우 강제 포맷 시도 후 실패 시 null 처리
            return null;
        }
    }

    private static String toSubcategoryCode(String detailType) {
        if (detailType == null) {
            throw new IllegalArgumentException("Video detail type cannot be null");
        }
        return switch (detailType.trim()) {
            case "영화", "MOVIE" -> "MOVIE";
            case "드라마", "DRAMA" -> "DRAMA";
            default -> throw new IllegalArgumentException("Unsupported video detail type: " + detailType);
        };
    }

    private record VideoBaseCsvRow(
            Long tmdbId,
            String subcategoryCode,
            String title,
            String description,
            String posterUrl,
            LocalDate releaseDate,
            String director,
            String rawGenre // 추가됨
    ) {
    }
}