package com.init.kwave.video.repository;

// 연관 작품 한 건과 함께 나온 배우 수
public interface RelatedVideoRow {

    Integer getContentId();

    Long getSharedCount();
}
