package com.init.kwave.video.repository;

// 기준 작품과 연관 작품에 함께 나온 배우 한 명
public interface SharedActorRow {

    Integer getContentId();

    Integer getActorId();

    String getName();
}
