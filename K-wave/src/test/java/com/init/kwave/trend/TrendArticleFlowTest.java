package com.init.kwave.trend;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.init.kwave.trend.client.GeminiTrendClient.CandidateDraft;
import com.init.kwave.trend.dto.TrendCandidateApproveRequest;
import com.init.kwave.trend.dto.TrendCandidateEvidence;
import com.init.kwave.trend.dto.TrendItemAdminResponse;
import com.init.kwave.trend.entity.TrendCandidateStatus;
import com.init.kwave.trend.entity.TrendDescriptionVerdict;
import com.init.kwave.trend.entity.TrendItem;
import com.init.kwave.trend.entity.TrendItemCandidate;
import com.init.kwave.trend.entity.TrendItemCategory;
import com.init.kwave.trend.entity.TrendItemCheckLog;
import com.init.kwave.trend.entity.TrendItemStatus;
import com.init.kwave.trend.entity.TrendRejectReason;
import com.init.kwave.trend.repository.TrendItemCandidateRepository;
import com.init.kwave.trend.repository.TrendItemCheckLogRepository;
import com.init.kwave.trend.repository.TrendItemRepository;
import com.init.kwave.trend.repository.TrendItemTranslationRepository;
import com.init.kwave.trend.service.TrendArticlePicker;
import com.init.kwave.trend.service.TrendCandidateService;
import com.init.kwave.trend.service.TrendCandidateService.ApprovedItem;
import com.init.kwave.trend.service.TrendCandidateWriter;
import com.init.kwave.trend.service.TrendItemArticleWriter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 대표 기사 판단 결과 저장·승인 링크·자동 거절·만료·다시 수집·공개 아이템 점검 반영을 H2 에서 실제 쿼리로 확인한다 (#131)
@DataJpaTest(properties = {
        "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:trendarticle;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password="
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class TrendArticleFlowTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneId.of("Asia/Seoul"));
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 9, 0);

    @Autowired TestEntityManager em;
    @Autowired TrendItemCandidateRepository candidateRepository;
    @Autowired TrendItemRepository itemRepository;
    @Autowired TrendItemTranslationRepository translationRepository;
    @Autowired TrendItemCheckLogRepository logRepository;

    private TrendCandidateWriter writer;
    private TrendCandidateService service;
    private TrendItemArticleWriter itemWriter;

    @BeforeEach
    void setUp() {
        writer = new TrendCandidateWriter(candidateRepository, itemRepository, new ObjectMapper());
        service = new TrendCandidateService(candidateRepository, itemRepository, translationRepository, writer, CLOCK);
        itemWriter = new TrendItemArticleWriter(itemRepository, candidateRepository, logRepository, writer);
    }

    @Test
    void 승인하면_대표_기사를_링크로_쓰고_판단_결과도_아이템에_옮긴다() {
        Integer id = saveCandidate("치이카와", TODAY);
        service.saveArticleReview(id, found("https://news/main", "치이카와 굿즈 오픈런", TrendDescriptionVerdict.SUPPORTED));
        flushAndClear();

        ApprovedItem approved = service.register(id, TrendCandidateApproveRequest.asIs(), true);
        flushAndClear();

        TrendItem item = itemRepository.findById(approved.trendItemId()).orElseThrow();
        assertThat(item.getReferenceUrl()).isEqualTo("https://news/main");
        assertThat(item.getArticleReview().getArticleTitle()).isEqualTo("치이카와 굿즈 오픈런");
        assertThat(item.getArticleReview().getDescriptionVerdict()).isEqualTo(TrendDescriptionVerdict.SUPPORTED);
        assertThat(item.isReferenceManual()).isFalse();
    }

    @Test
    void 관리자가_링크를_직접_넣으면_그_링크로_승인하고_직접_지정으로_표시한다() {
        Integer id = saveCandidate("치이카와", TODAY);
        flushAndClear();

        ApprovedItem approved = service.register(id, withLink("https://news/manual"), false);
        flushAndClear();

        TrendItem item = itemRepository.findById(approved.trendItemId()).orElseThrow();
        assertThat(item.getReferenceUrl()).isEqualTo("https://news/manual");
        assertThat(item.isReferenceManual()).isTrue();
        assertThat(item.getArticleReview()).isNull();
    }

    @Test
    void 직접_넣은_링크는_http_https_만_받는다() {
        Integer id = saveCandidate("치이카와", TODAY);
        flushAndClear();

        assertThatThrownBy(() -> service.register(id, withLink("javascript:alert(1)"), false))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("http");
    }

    @Test
    void 대표_기사를_못_찾으면_이유만_남기고_자동_거절하면_사람이_고르는_이유가_아니다() {
        Integer id = saveCandidate("치이카와", TODAY);
        service.saveArticleReview(id, TrendArticlePicker.Result.notFound("제목에 이름이 나오는 기사가 없음"));
        flushAndClear();
        TrendItemCandidate saved = candidateRepository.findById(id).orElseThrow();
        assertThat(saved.getArticleUrl()).isNull();
        assertThat(saved.getArticleReview().getArticleReason()).isEqualTo("제목에 이름이 나오는 기사가 없음");
        assertThat(saved.hasConfirmedArticle()).isFalse();

        service.rejectAutomatically(id, TrendRejectReason.NO_ARTICLE);
        flushAndClear();

        assertThat(candidateRepository.findById(id).orElseThrow().getRejectReason()).isEqualTo(TrendRejectReason.NO_ARTICLE);
        assertThat(TrendRejectReason.NO_ARTICLE.selectable()).isFalse();
        assertThatThrownBy(() -> service.rejectAutomatically(saveCandidate("두쫀쿠", TODAY), TrendRejectReason.NOT_TREND))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 처음_잡힌_지_14일이_지난_대기_후보는_만료로_정리한다() {
        Integer old = saveCandidate("오래된 유행", TODAY.minusDays(14));
        Integer recent = saveCandidate("새 유행", TODAY.minusDays(13));
        flushAndClear();

        assertThat(service.expireStale()).isEqualTo(1);
        flushAndClear();

        assertThat(candidateRepository.findById(old).orElseThrow().getRejectReason()).isEqualTo(TrendRejectReason.EXPIRED);
        assertThat(candidateRepository.findById(recent).orElseThrow().getStatus()).isEqualTo(TrendCandidateStatus.PENDING);
    }

    @Test
    void 기사_없음_만료로_거절된_이름은_다시_수집되면_대기로_돌아오고_사람_판단_예시에서_빠진다() {
        Integer noArticle = saveCandidate("치이카와", TODAY.minusDays(3));
        Integer notTrend = saveCandidate("광고템", TODAY.minusDays(3));
        service.rejectAutomatically(noArticle, TrendRejectReason.NO_ARTICLE);
        service.reject(notTrend, TrendRejectReason.NOT_TREND);
        flushAndClear();

        // 건너뛰기 목록: 사람이 거절한 것만, 예시: 사람 판단만
        assertThat(writer.knownNames().skip()).containsExactly("광고템");
        assertThat(writer.knownNames().history()).extracting(j -> j.name()).containsExactly("광고템");

        writer.save(draft("치이카와"), evidence("again"), Optional.empty(), null, TODAY);
        flushAndClear();

        TrendItemCandidate reopened = candidateRepository.findById(noArticle).orElseThrow();
        assertThat(reopened.getStatus()).isEqualTo(TrendCandidateStatus.PENDING);
        assertThat(reopened.getRejectReason()).isNull();
        assertThat(reopened.getFirstSeenOn()).isEqualTo(TODAY);
    }

    @Test
    void 점검에서_링크를_유지하거나_바꾸면_판단_결과와_기록을_남긴다() {
        Integer kept = saveItem("T0001", "두쫀쿠", "https://news/old");
        Integer replaced = saveItem("T0002", "한정선", "https://news/listicle");
        flushAndClear();

        itemWriter.apply(kept, TrendItemCheckLog.Outcome.KEPT,
                TrendArticlePicker.Result.found("https://news/old", "두쫀쿠 열풍", "주제 기사", TrendDescriptionVerdict.SUPPORTED, List.of(), true), NOW);
        itemWriter.apply(replaced, TrendItemCheckLog.Outcome.REPLACED,
                TrendArticlePicker.Result.found("https://news/main", "한정선 오픈런", "주제 기사", TrendDescriptionVerdict.PARTIAL,
                        List.of("백화점 매장"), false), NOW);
        flushAndClear();

        assertThat(itemRepository.findById(kept).orElseThrow().getReferenceUrl()).isEqualTo("https://news/old");
        TrendItem changed = itemRepository.findById(replaced).orElseThrow();
        assertThat(changed.getReferenceUrl()).isEqualTo("https://news/main");
        assertThat(changed.getArticleReview().claims()).containsExactly("백화점 매장");
        assertThat(changed.getStatus()).isEqualTo(TrendItemStatus.ACTIVE);
        assertThat(itemWriter.recentLogs()).extracting(l -> l.outcome())
                .containsExactlyInAnyOrder(TrendItemCheckLog.Outcome.KEPT, TrendItemCheckLog.Outcome.REPLACED);
    }

    @Test
    void 점검에서_내리면_아이템을_숨기고_후보_출신이면_후보도_자동_이유로_거절한다() {
        Integer id = saveCandidate("KATSEYE", TODAY);
        service.saveArticleReview(id, found("https://news/cortis", "코르티스 1주년", TrendDescriptionVerdict.SUPPORTED));
        ApprovedItem approved = service.register(id, TrendCandidateApproveRequest.asIs(), true);
        Integer csvItem = saveItem("T0003", "말랑이", "https://news/other");
        flushAndClear();

        itemWriter.apply(approved.trendItemId(), TrendItemCheckLog.Outcome.HIDDEN_MISMATCH,
                TrendArticlePicker.Result.found("https://news/katseye", "캣츠아이 헤드라이너", "주제 기사",
                        TrendDescriptionVerdict.UNSUPPORTED, List.of("결성 1주년 서울 팝업"), false), NOW);
        itemWriter.apply(csvItem, TrendItemCheckLog.Outcome.HIDDEN_NO_ARTICLE,
                TrendArticlePicker.Result.notFound("유행을 설명하는 기사가 없음"), NOW);
        flushAndClear();

        TrendItem hidden = itemRepository.findById(approved.trendItemId()).orElseThrow();
        assertThat(hidden.isHidden()).isTrue();
        // 내릴 때는 링크를 바꾸지 않는다
        assertThat(hidden.getReferenceUrl()).isEqualTo("https://news/cortis");
        assertThat(candidateRepository.findById(id).orElseThrow().getRejectReason()).isEqualTo(TrendRejectReason.DESCRIPTION_MISMATCH);
        assertThat(itemRepository.findById(csvItem).orElseThrow().isHidden()).isTrue();
    }

    @Test
    void 관리자가_링크를_바꾸면_직접_지정으로_표시하고_판단_결과는_비운다() {
        Integer id = saveItem("T0001", "두쫀쿠", "https://news/old");
        itemWriter.apply(id, TrendItemCheckLog.Outcome.KEPT,
                TrendArticlePicker.Result.found("https://news/old", "두쫀쿠 열풍", "주제 기사", TrendDescriptionVerdict.SUPPORTED, List.of(), true), NOW);
        flushAndClear();

        TrendItemAdminResponse response = itemWriter.changeReference(id, "https://news/new");
        flushAndClear();

        assertThat(response.referenceManual()).isTrue();
        assertThat(response.referenceUrl()).isEqualTo("https://news/new");
        assertThat(itemRepository.findById(id).orElseThrow().getArticleReview()).isNull();
        assertThat(itemWriter.snapshot(id).manual()).isTrue();
    }

    private Integer saveCandidate(String name, LocalDate seenOn) {
        TrendItemCandidate candidate = candidateRepository.save(TrendItemCandidate.builder().name(name).category(TrendItemCategory.ITEM)
                .searchKeywords(name).description("설명").evidence("[]").mentionCount(1).seenOn(seenOn).build());
        return candidate.getTrendItemCandidateId();
    }

    private Integer saveItem(String externalId, String name, String url) {
        return itemRepository.save(TrendItem.builder().externalItemId(externalId).name(name).category(TrendItemCategory.FOOD)
                .searchKeywords(name).description("설명").referenceUrl(url).startedOn(TODAY.minusMonths(1)).build()).getTrendItemId();
    }

    private static TrendArticlePicker.Result found(String url, String title, TrendDescriptionVerdict verdict) {
        return TrendArticlePicker.Result.found(url, title, "주제 기사", verdict, List.of(), false);
    }

    private static TrendCandidateApproveRequest withLink(String url) {
        return new TrendCandidateApproveRequest(null, null, null, null, null, null, null, true, url);
    }

    private static CandidateDraft draft(String name) {
        return new CandidateDraft(name, "ITEM", null, List.of(name), "설명", "예문", null, null, List.of(0), null);
    }

    private static List<TrendCandidateEvidence> evidence(String id) {
        return List.of(new TrendCandidateEvidence("NAVER_NEWS", "기사 " + id, "https://" + id));
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }
}
