package com.init.kwave.artist.dto;

// 멤버 CSV 적재 결과. deleted 는 CSV 에 있는 아티스트의 멤버 중 CSV 에서 빠진 멤버 수,
// markedAsGroup 은 솔로로 들어가 있다가 멤버가 생겨 그룹으로 바꾼 아티스트 수,
// soloLinked 는 솔로 아티스트와 이은 멤버 수, soloSkipped 는 solo_artist_id 가 있지만 모르는 ID·그룹이라 잇지 못한 수
public record MemberImportResult(
        int totalRows,
        int inserted,
        int updated,
        int deleted,
        int markedAsGroup,
        int skippedNoArtist,
        int skippedInvalid,
        int soloLinked,
        int soloSkipped
) {
}
