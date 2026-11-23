package com.init.kwave.video.repository;

// 원본 장르 이름 하나와 거기 연결된 공통 장르 코드 하나
public interface GenreNameCodeRow {

    String getGenreName();

    String getCode();
}
