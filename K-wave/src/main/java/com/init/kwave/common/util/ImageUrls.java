package com.init.kwave.common.util;

// 원본 해상도(TMDB original) 이미지 주소를 목록·카드용 작은 크기 주소로 바꾼다
public final class ImageUrls {

    private static final String ORIGINAL = "/t/p/original/";
    private static final String POSTER_THUMB = "/t/p/w342/";
    private static final String PROFILE_THUMB = "/t/p/w185/";

    private ImageUrls() {
    }

    // 포스터 썸네일(w342) 주소. TMDB original 주소가 아니면 원래 주소를 그대로 돌려준다
    public static String posterThumb(String url) {
        return resize(url, POSTER_THUMB);
    }

    // 배우 사진 썸네일(w185) 주소. TMDB original 주소가 아니면 원래 주소를 그대로 돌려준다
    public static String profileThumb(String url) {
        return resize(url, PROFILE_THUMB);
    }

    private static String resize(String url, String size) {
        if (url == null || !url.contains(ORIGINAL)) {
            return url;
        }
        return url.replace(ORIGINAL, size);
    }
}
