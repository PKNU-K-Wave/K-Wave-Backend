package com.init.kwave.recommendation.personal;

// 개인화 추천에서 조정할 숫자를 한곳에 모은다. 실제 사용 결과를 보고 여기만 바꾸면 된다
public final class RecommendationWeights {

    // 취향 = 전체 찜 기준 70% + 최근 찜 기준 30%
    public static final double LONG_TERM_SHARE = 0.7;
    public static final double RECENT_SHARE = 0.3;
    public static final int RECENT_FAVORITE_COUNT = 10;

    // 취향 자리 비율. 찜이 적으면 취향을 확신하기 어려워 탐색 자리를 늘린다
    public static final double TASTE_SLOT_RATIO = 0.8;
    public static final double FEW_FAVORITES_TASTE_SLOT_RATIO = 0.5;
    public static final int FEW_FAVORITES_THRESHOLD = 5;

    // 취향 비율이 이보다 작은 장르는 자리를 주지 않는다
    public static final double MIN_GENRE_SHARE = 0.05;

    // 한 번에 만드는 추천 목록 길이 (페이지는 이 안에서 자른다)
    public static final int MAX_LIST_SIZE = 100;

    // 곡: 한 페이지에 같은 가수는 최대 이만큼
    public static final int MAX_SAME_GROUP_PER_PAGE = 2;

    // 최신성: 이 햇수만큼 지나면 0
    public static final int RECENCY_YEARS = 30;

    // 평점 신뢰도: 투표가 이보다 적으면 전체 평균 쪽으로 끌어내린다
    public static final int QUALITY_VOTE_FLOOR = 30;
    // 인기순(찜 없을 때·탐색 자리): 투표가 충분한 작품을 더 강하게 우선한다
    public static final int POPULARITY_VOTE_FLOOR = 100;

    // 점수 = 취향 일치 + 평점 신뢰도 + 최신성
    public static final DomainWeights VIDEO = new DomainWeights(0.7, 0.2, 0.1);
    // 곡·아티스트는 평점이 없어 평점 신뢰도 자리에 인기 점수(Last.fm 청취자 수)를 쓴다.
    // 같은 장르 안에서 대표곡이 청취자 몇 명짜리 수록곡보다 앞에 오게 한다
    public static final DomainWeights MUSIC = new DomainWeights(0.7, 0.2, 0.1);

    // 음식: 평점·출시일이 없어 평점 신뢰도 자리에 인기 점수(위키백과 언어판 수)를 쓰고 최신성은 쓰지 않는다
    public static final DomainWeights FOOD = new DomainWeights(0.7, 0.3, 0.0);

    // Last.fm 에서 찾지 못한 곡의 인기 점수. 타이틀곡이면 이만큼, 아니면 0
    public static final double UNMATCHED_TITLE_TRACK_POPULARITY = 0.1;

    public record DomainWeights(double taste, double quality, double recency) {
    }

    private RecommendationWeights() {
    }
}
