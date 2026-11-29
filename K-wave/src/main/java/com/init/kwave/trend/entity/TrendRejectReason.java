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
    WITHDRAWN;

    /** 관리 페이지에서 사람이 고를 수 있는 이유인지 **/
    public boolean selectable() {
        return this != LOW_SEARCH && this != WITHDRAWN;
    }
}
