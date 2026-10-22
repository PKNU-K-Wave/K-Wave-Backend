package com.init.kwave.video.repository;

// 공통 장르 코드 하나와 그 장르의 영상 수
public interface GenreCountRow {

    String getCode();

    Long getCount();
}
