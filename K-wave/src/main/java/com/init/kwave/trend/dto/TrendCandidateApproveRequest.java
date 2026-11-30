package com.init.kwave.trend.dto;

import com.init.kwave.trend.entity.TrendItemCategory;

// 승인하면서 고칠 값. 비워 두면 초안을 그대로 쓴다. withImage=false 면 이미지 없이 등록 (기본 true).
// referenceUrl 을 넣으면 대표 기사 판단 없이 그 링크로 승인한다 (관리자가 직접 지정한 링크, #131)
public record TrendCandidateApproveRequest(
        String name,
        TrendItemCategory category,
        String nameRomanized,
        String searchKeywords,
        String description,
        String example,
        String exampleRomanized,
        Boolean withImage,
        String referenceUrl
) {
    public static TrendCandidateApproveRequest asIs() {
        return new TrendCandidateApproveRequest(null, null, null, null, null, null, null, true, null);
    }

    public boolean imageWanted() {
        return withImage == null || withImage;
    }

    /** 관리자가 직접 넣은 링크 (비었으면 null) **/
    public String manualReferenceUrl() {
        return referenceUrl == null || referenceUrl.isBlank() ? null : referenceUrl.trim();
    }
}
