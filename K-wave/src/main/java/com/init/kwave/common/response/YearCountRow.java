package com.init.kwave.common.response;

// 연도별 개수 집계 결과 (곡·영상의 연도별 개수 쿼리가 같이 쓴다)
public interface YearCountRow {

    Integer getReleaseYear();

    Long getTotal();
}
