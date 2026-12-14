package com.init.kwave.video.dto;

// OTT 바로가기 CSV(k_video_ott.csv) 적재 결과 요약.
// deleted 는 CSV 에 없어 지운 줄, skippedNoVideo 는 tmdb_id 에 해당하는 영상이 DB 에 없는 줄,
// skippedInvalid 는 OTT 이름이나 주소가 허용 목록에 맞지 않는 줄
public record VideoOttImportResult(
        int totalProcessed,
        int inserted,
        int updated,
        int deleted,
        int skippedNoVideo,
        int skippedInvalid
) {
}
