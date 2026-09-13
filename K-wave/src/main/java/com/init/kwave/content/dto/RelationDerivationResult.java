package com.init.kwave.content.dto;

// CO_STAR 등 연관관계 자동 도출 적재 결과 요약
public record RelationDerivationResult(
        long videoActorRows,
        int actorsScanned,
        int pairsDerived,
        int created,
        int skippedExisting
) {
}
