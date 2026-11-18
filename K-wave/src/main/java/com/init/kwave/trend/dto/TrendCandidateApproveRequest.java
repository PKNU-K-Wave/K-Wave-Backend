package com.init.kwave.trend.dto;

import com.init.kwave.trend.entity.TrendItemCategory;

// 승인하면서 고칠 값. 비워 두면 초안을 그대로 쓴다. withImage=false 면 이미지 없이 등록 (기본 true)
public record TrendCandidateApproveRequest(
        String name,
        TrendItemCategory category,
        String nameRomanized,
        String searchKeywords,
        String description,
        String example,
        String exampleRomanized,
        Boolean withImage
) {
    public static TrendCandidateApproveRequest asIs() {
        return new TrendCandidateApproveRequest(null, null, null, null, null, null, null, true);
    }

    public boolean imageWanted() {
        return withImage == null || withImage;
    }
}
