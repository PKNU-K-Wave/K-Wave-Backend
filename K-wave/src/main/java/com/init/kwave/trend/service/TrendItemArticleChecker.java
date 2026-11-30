package com.init.kwave.trend.service;

import com.init.kwave.trend.dto.TrendItemCheckResult;
import com.init.kwave.trend.dto.TrendItemCheckResult.Entry;
import com.init.kwave.trend.entity.TrendDescriptionVerdict;
import com.init.kwave.trend.entity.TrendItemCheckLog.Outcome;
import com.init.kwave.trend.service.TrendItemArticleWriter.ItemSnapshot;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

// 공개 아이템 자동 점검 (#131): 대표 기사를 다시 고르고 설명을 대조해 유지·링크 교체·내림을 정한다.
// 서버 시작 시 1회(최근 점검한 아이템은 건너뜀)와 매주 월요일에 돈다. 대표 기사가 없거나 설명의 핵심이 기사와 다르면 내린다.
// 판단을 못 했으면(키 없음·호출 실패) 바꾸지 않고, 관리자가 직접 지정한 링크는 일괄 점검에서 건드리지 않는다
@Slf4j
@Service
public class TrendItemArticleChecker {

    // 이 기간 안에 점검한 아이템은 일괄 점검에서 건너뛴다 (서버를 자주 다시 켜도 반복 호출하지 않게, 매주 점검은 돈다)
    static final int RECHECK_AFTER_DAYS = 6;

    private final TrendItemArticleWriter writer;
    private final TrendArticlePicker picker;
    private final Clock clock;

    public TrendItemArticleChecker(TrendItemArticleWriter writer, TrendArticlePicker picker, Clock trendClock) {
        this.writer = writer;
        this.picker = picker;
        this.clock = trendClock;
    }

    /** 공개 아이템 전부 점검. force 면 최근 점검한 아이템도 다시 본다 (관리자 직접 지정 링크·숨긴 아이템은 제외) **/
    public TrendItemCheckResult checkAll(boolean force) {
        LocalDateTime recent = LocalDateTime.now(clock).minusDays(RECHECK_AFTER_DAYS);
        List<Entry> entries = new ArrayList<>();
        List<ItemSnapshot> targets = new ArrayList<>();
        for (ItemSnapshot item : writer.snapshots()) {
            if (item.hidden()) {
                continue;
            }
            if (item.manual()) {
                entries.add(skipped(item, "SKIPPED_MANUAL", "관리자가 직접 지정한 링크"));
            } else if (!force && item.checkedAt() != null && item.checkedAt().isAfter(recent)) {
                entries.add(skipped(item, "SKIPPED_RECENT", "최근 " + RECHECK_AFTER_DAYS + "일 안에 점검함"));
            } else {
                targets.add(item);
            }
        }
        // 여러 아이템을 한 번에 판단한다 (Gemini 무료 등급 하루 요청 수가 적어서)
        entries.addAll(check(targets));
        TrendItemCheckResult result = summarize(entries);
        log.info("유행 아이템 대표 기사 점검: 유지 {}, 교체 {}, 기사 없음으로 내림 {}, 설명 불일치로 내림 {}, 판단 못 함 {}, 건너뜀 {}",
                result.kept(), result.replaced(), result.hiddenNoArticle(), result.hiddenMismatch(), result.unavailable(),
                result.skipped());
        return result;
    }

    /** 아이템 하나 점검 (관리 페이지 "대표 기사 다시 고르기"). 직접 지정한 링크도 다시 고른다 **/
    public Entry checkOne(Integer trendItemId) {
        ItemSnapshot item = writer.snapshot(trendItemId);
        if (item.hidden()) {
            return skipped(item, "SKIPPED_HIDDEN", "내린 아이템");
        }
        return check(List.of(item)).get(0);
    }

    private List<Entry> check(List<ItemSnapshot> items) {
        List<TrendArticlePicker.Result> results = picker.pickAll(items.stream()
                .map(item -> new TrendArticlePicker.Request(item.name(), item.category(), item.keywords(), item.description(),
                        item.referenceUrl(), item.evidence()))
                .toList());
        List<Entry> entries = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            ItemSnapshot item = items.get(i);
            TrendArticlePicker.Result result = results.get(i);
            if (result.unavailable()) {
                entries.add(entry(item, "UNAVAILABLE", result));
                continue;
            }
            Outcome outcome = decide(result);
            writer.apply(item.trendItemId(), outcome, result, LocalDateTime.now(clock));
            entries.add(entry(item, outcome.name(), result));
        }
        return entries;
    }

    /** 대표 기사 없음 → 내림, 설명 핵심 불일치 → 내림, 지금 링크 통과 → 유지, 다른 기사 → 교체 **/
    static Outcome decide(TrendArticlePicker.Result result) {
        if (!result.found()) {
            return Outcome.HIDDEN_NO_ARTICLE;
        }
        if (result.verdict() == TrendDescriptionVerdict.UNSUPPORTED) {
            return Outcome.HIDDEN_MISMATCH;
        }
        return result.keptCurrent() ? Outcome.KEPT : Outcome.REPLACED;
    }

    private static Entry entry(ItemSnapshot item, String outcome, TrendArticlePicker.Result r) {
        return new Entry(item.trendItemId(), item.externalItemId(), item.name(), outcome, r.url(), r.title(), r.reason(),
                r.verdict(), r.unsupportedClaims());
    }

    private static Entry skipped(ItemSnapshot item, String outcome, String reason) {
        return new Entry(item.trendItemId(), item.externalItemId(), item.name(), outcome, item.referenceUrl(), null, reason,
                null, List.of());
    }

    private static TrendItemCheckResult summarize(List<Entry> entries) {
        int kept = 0, replaced = 0, noArticle = 0, mismatch = 0, unavailable = 0, skipped = 0;
        for (Entry e : entries) {
            switch (e.outcome()) {
                case "KEPT" -> kept++;
                case "REPLACED" -> replaced++;
                case "HIDDEN_NO_ARTICLE" -> noArticle++;
                case "HIDDEN_MISMATCH" -> mismatch++;
                case "UNAVAILABLE" -> unavailable++;
                default -> skipped++;
            }
        }
        return new TrendItemCheckResult(kept, replaced, noArticle, mismatch, unavailable, skipped, entries);
    }
}
