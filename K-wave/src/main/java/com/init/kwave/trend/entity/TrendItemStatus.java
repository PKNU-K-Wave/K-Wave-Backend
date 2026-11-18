package com.init.kwave.trend.entity;

public enum TrendItemStatus {
    // 유행 중
    ACTIVE,
    // 유행이 지난 아이템 (끝물이 4주 이어짐). 다시 뜨면 ACTIVE 로 돌아온다 (대방어 같은 계절 아이템)
    PAST
}
