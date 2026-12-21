package com.init.kwave.video.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.filming.dto.FilmingLocationImportResult;
import com.init.kwave.filming.dto.FilmingLocationTranslationImportResult;
import com.init.kwave.filming.service.FilmingLocationCsvImportService;
import com.init.kwave.video.dto.ActorTranslationImportResult;
import com.init.kwave.video.dto.BackgroundImportResult;
import com.init.kwave.video.dto.CastOrderFillResult;
import com.init.kwave.video.dto.FamousLineImportResult;
import com.init.kwave.video.dto.FamousLineTranslationImportResult;
import com.init.kwave.video.dto.NameTranslationImportResult;
import com.init.kwave.video.dto.TranslationImportResult;
import com.init.kwave.video.dto.VideoBulkImportResult;
import com.init.kwave.video.dto.VideoCsvImportResult;
import com.init.kwave.video.dto.VideoOttImportResult;
import com.init.kwave.video.dto.VideoSimilarImportResult;
import com.init.kwave.video.dto.VideoTrailerImportResult;
import com.init.kwave.video.service.ActorTranslationCsvImportService;
import com.init.kwave.video.service.CrewNameTranslationCsvImportService;
import com.init.kwave.video.service.FamousLineCsvImportService;
import com.init.kwave.video.service.FamousLineTranslationCsvImportService;
import com.init.kwave.video.service.VideoBackgroundCsvImportService;
import com.init.kwave.video.service.VideoBackgroundTranslationCsvImportService;
import com.init.kwave.video.service.VideoCastOrderFillService;
import com.init.kwave.video.service.VideoCsvImportService;
import com.init.kwave.video.service.VideoOttCsvImportService;
import com.init.kwave.video.service.VideoSimilarCsvImportService;
import com.init.kwave.video.service.VideoTrailerCsvImportService;
import com.init.kwave.video.service.VideoTranslationCsvImportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Path;

@RestController
@RequestMapping("/api/v1/import/videos")
@RequiredArgsConstructor
public class VideoCsvImportController {

    private final VideoCsvImportService videoCsvImportService;
    private final VideoBackgroundCsvImportService videoBackgroundCsvImportService;
    private final VideoCastOrderFillService videoCastOrderFillService;
    private final VideoTranslationCsvImportService videoTranslationCsvImportService;
    private final VideoBackgroundTranslationCsvImportService videoBackgroundTranslationCsvImportService;
    private final FamousLineCsvImportService famousLineCsvImportService;
    private final FamousLineTranslationCsvImportService famousLineTranslationCsvImportService;
    private final ActorTranslationCsvImportService actorTranslationCsvImportService;
    private final CrewNameTranslationCsvImportService crewNameTranslationCsvImportService;
    private final VideoOttCsvImportService videoOttCsvImportService;
    private final VideoTrailerCsvImportService videoTrailerCsvImportService;
    private final VideoSimilarCsvImportService videoSimilarCsvImportService;
    private final FilmingLocationCsvImportService filmingLocationCsvImportService;

    // 이미 적재된 출연 행에 출연 순서(배우1~배우5)를 채운다 (DB 를 비우지 않는 보정, 여러 번 실행해도 안전)
    @PostMapping("/cast-order")
    public ResponseEntity<ApiResponse<CastOrderFillResult>> fillCastOrder(
            @RequestParam String path
    ) {
        CastOrderFillResult result = videoCastOrderFillService.fillCastOrder(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "출연 순서 보정 완료"));
    }

    // 문화 배경 CSV 적재 (영상별 한국어 배경 설명)
    @PostMapping("/background")
    public ResponseEntity<ApiResponse<BackgroundImportResult>> importBackgroundCsv(
            @RequestParam String path
    ) {
        BackgroundImportResult result = videoBackgroundCsvImportService.importBackgroundCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "문화 배경 CSV 적재 완료"));
    }

    // 문화 배경 번역 CSV 적재 (기계번역한 en/zh/ja 배경 설명, 다시 실행하면 새 값으로 바꿈)
    @PostMapping("/background-translations")
    public ResponseEntity<ApiResponse<TranslationImportResult>> importBackgroundTranslationCsv(
            @RequestParam String path
    ) {
        TranslationImportResult result = videoBackgroundTranslationCsvImportService.importBackgroundTranslationCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "문화 배경 번역 CSV 적재 완료"));
    }

    // 명대사 CSV 적재 (작품별 한국어 명대사, (작품, 순번)으로 찾아 다시 실행하면 새 값으로 바꿈)
    @PostMapping("/famous-lines")
    public ResponseEntity<ApiResponse<FamousLineImportResult>> importFamousLineCsv(
            @RequestParam String path
    ) {
        FamousLineImportResult result = famousLineCsvImportService.importFamousLineCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "명대사 CSV 적재 완료"));
    }

    // 명대사 번역 CSV 적재 (기계번역한 en/zh/ja 명대사, 명대사 적재 이후에 호출, 다시 실행하면 새 값으로 바꿈)
    @PostMapping("/famous-line-translations")
    public ResponseEntity<ApiResponse<FamousLineTranslationImportResult>> importFamousLineTranslationCsv(
            @RequestParam String path
    ) {
        FamousLineTranslationImportResult result = famousLineTranslationCsvImportService.importTranslationCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "명대사 번역 CSV 적재 완료"));
    }

    // 작품 번역 CSV 적재 (TMDB 에서 받은 en/zh/ja 제목·줄거리, 다시 실행하면 새 값으로 바꿈)
    // 배우 이름 번역 CSV(k_actor_name_translation.csv, en/zh/ja) 적재. TMDB 인물 ID 로 배우를 찾는다
    @PostMapping("/actor-translations")
    public ResponseEntity<ApiResponse<ActorTranslationImportResult>> importActorTranslationCsv(
            @RequestParam String path
    ) {
        ActorTranslationImportResult result = actorTranslationCsvImportService.importTranslationCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result));
    }

    // 감독 이름 번역 CSV(k_director_name_translation.csv, en/zh/ja). 감독은 video.director_tmdb_id 로 이어진다
    @PostMapping("/director-translations")
    public ResponseEntity<ApiResponse<NameTranslationImportResult>> importDirectorTranslationCsv(
            @RequestParam String path
    ) {
        return ResponseEntity.ok(ApiResponse.ok(crewNameTranslationCsvImportService.importDirectorCsv(Path.of(path))));
    }

    // 배역 이름 영문 표기 CSV(k_character_name_translation.csv). en·ja·zh 화면 모두 이 표기를 쓴다
    @PostMapping("/character-translations")
    public ResponseEntity<ApiResponse<NameTranslationImportResult>> importCharacterTranslationCsv(
            @RequestParam String path
    ) {
        return ResponseEntity.ok(ApiResponse.ok(crewNameTranslationCsvImportService.importCharacterCsv(Path.of(path))));
    }

    @PostMapping("/translations")
    public ResponseEntity<ApiResponse<TranslationImportResult>> importTranslationCsv(
            @RequestParam String path
    ) {
        TranslationImportResult result = videoTranslationCsvImportService.importTranslationCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "작품 번역 CSV 적재 완료"));
    }

    // 작품별 OTT 바로가기(k_video_ott.csv)를 DB 와 같게 맞춘다 (추가·수정·CSV 에 없는 줄 삭제, #151)
    @PostMapping("/ott")
    public ResponseEntity<ApiResponse<VideoOttImportResult>> importOttCsv(
            @RequestParam String path
    ) {
        VideoOttImportResult result = videoOttCsvImportService.importOttCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "OTT 바로가기 CSV 적재 완료"));
    }

    // 작품별 유튜브 예고편(k_video_trailer.csv)을 DB 와 같게 맞춘다 (추가·수정·CSV 에 없는 줄 삭제, #161)
    @PostMapping("/trailer")
    public ResponseEntity<ApiResponse<VideoTrailerImportResult>> importTrailerCsv(
            @RequestParam String path
    ) {
        VideoTrailerImportResult result = videoTrailerCsvImportService.importTrailerCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "예고편 CSV 적재 완료"));
    }

    // 작품별 내용이 비슷한 작품(k_video_similar.csv)으로 다시 채운다 (기존 줄 모두 지우고 적재, #167)
    @PostMapping("/similar")
    public ResponseEntity<ApiResponse<VideoSimilarImportResult>> importSimilarCsv(
            @RequestParam String path
    ) {
        VideoSimilarImportResult result = videoSimilarCsvImportService.importSimilarCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "비슷한 작품 CSV 적재 완료"));
    }

    // 작품 촬영지(k_video_filming_location.csv)를 DB 와 같게 맞춘다 (추가·수정·CSV 에 없는 곳 삭제, #173)
    @PostMapping("/filming-locations")
    public ResponseEntity<ApiResponse<FilmingLocationImportResult>> importFilmingLocationCsv(
            @RequestParam String path
    ) {
        FilmingLocationImportResult result = filmingLocationCsvImportService.importLocationCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "촬영지 CSV 적재 완료"));
    }

    // 촬영지 장소 이름·시·도·장면 번역(k_video_filming_location_translation.csv, en/ja/zh) 적재 (#173)
    @PostMapping("/filming-locations/translations")
    public ResponseEntity<ApiResponse<FilmingLocationTranslationImportResult>> importFilmingLocationTranslationCsv(
            @RequestParam String path
    ) {
        FilmingLocationTranslationImportResult result =
                filmingLocationCsvImportService.importTranslationCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "촬영지 번역 CSV 적재 완료"));
    }

    // CSV 전체 적재 (video 2000행 + actor + video_actor)
    @PostMapping("/base")
    public ResponseEntity<ApiResponse<VideoBulkImportResult>> importAllBaseCsv(
            @RequestParam String path
    ) {
        VideoBulkImportResult result = videoCsvImportService.importAllBaseCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "Video CSV 전체 적재 완료"));
    }

    @PostMapping("/base/first")
    public ResponseEntity<ApiResponse<VideoCsvImportResult>> importFirstBaseCsv(
            @RequestParam String path
    ) {
        System.out.println("API 호출됨");
        System.out.println("PATH = " + path);

        VideoCsvImportResult result = videoCsvImportService.importFirstBaseCsv(Path.of(path));
        return ResponseEntity.ok(ApiResponse.ok(result, "Imported first video base CSV row"));
    }
}
