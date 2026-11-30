package com.init.kwave.trend.entity;

// 후보를 거절한 이유. 사람이 고른 이유는 다음 Gemini 판단의 예시로 쓴다
public enum TrendRejectReason {
    // 유행 아님
    NOT_TREND,
    // 한국 것 아님
    NOT_KOREAN,
    // 광고·홍보
    AD,
    // 이미 있는 아이템·후보와 중복
    DUPLICATE,
    // 기타
    OTHER,
    // 검색량 기준 미달로 서버가 거절함 (사람 판단이 아니라 예시로 쓰지 않는다)
    LOW_SEARCH,
    // 승인했다가 내림 (자동 승인이 틀린 경우 등)
    WITHDRAWN,
    // 유행을 설명하는 대표 기사를 찾지 못해 서버가 거절·내림 (#131)
    NO_ARTICLE,
    // 설명의 핵심이 대표 기사와 맞지 않아 서버가 내림 (#131)
    DESCRIPTION_MISMATCH,
    // 14일 동안 자동 승인 조건을 못 채워 서버가 정리함 (#131)
    EXPIRED;

    /** 관리 페이지에서 사람이 고를 수 있는 이유인지 **/
    public boolean selectable() {
        return this != LOW_SEARCH && this != WITHDRAWN && !automatic();
    }

    /** 서버가 자동으로 내린 판단인지 (사람 판단이 아니라 Gemini 에 넘기는 관리자 판단 예시에서 뺀다) **/
    public boolean automatic() {
        return this == LOW_SEARCH || this == NO_ARTICLE || this == DESCRIPTION_MISMATCH || this == EXPIRED;
    }

    /** 다시 수집되면 대기로 되돌릴 이유인지 (기사가 나중에 생기거나 유행이 다시 올 수 있음) **/
    public boolean reopenable() {
        return this == NO_ARTICLE || this == EXPIRED;
    }
}
