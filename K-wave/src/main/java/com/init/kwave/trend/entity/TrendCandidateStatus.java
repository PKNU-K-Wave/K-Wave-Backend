package com.init.kwave.trend.entity;

public enum TrendCandidateStatus {
    // 검토 대기
    PENDING,
    // 승인해서 유행 아이템으로 등록함
    APPROVED,
    // 거절함. 같은 이름은 다시 대기 목록에 올리지 않는다
    REJECTED
}
