package com.init.kwave.trend.entity;

// 아이템 설명이 대표 기사로 확인되는지 (#131)
public enum TrendDescriptionVerdict {
    // 설명이 기사 내용과 맞음
    SUPPORTED,
    // 핵심(무엇인지, 왜 유행인지)은 맞고 세부 내용만 기사에 없음
    PARTIAL,
    // 무엇인지나 왜 유행인지가 기사와 다르거나 기사에 없음
    UNSUPPORTED
}
