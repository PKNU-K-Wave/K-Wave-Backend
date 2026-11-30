package com.init.kwave.trend;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.init.kwave.trend.client.GeminiTrendClient.AiReview;
import com.init.kwave.trend.client.GeminiTrendClient.CandidateDraft;
import com.init.kwave.trend.client.GeminiTrendClient.Judgment;
import com.init.kwave.trend.client.NaverDataLabClient;
import com.init.kwave.trend.client.GeminiTrendClient.TranslationDraft;
import com.init.kwave.trend.client.WikimediaImageClient.Image;
import com.init.kwave.trend.dto.TrendCandidateApproveRequest;
import com.init.kwave.trend.dto.TrendCandidateEvidence;
import com.init.kwave.trend.dto.TrendCandidateResponse;
import com.init.kwave.trend.dto.TrendItemResponse;
import com.init.kwave.trend.entity.TrendAiConfidence;
import com.init.kwave.trend.entity.TrendAiRecommendation;
import com.init.kwave.trend.entity.TrendCandidateStatus;
import com.init.kwave.trend.entity.TrendDescriptionVerdict;
import com.init.kwave.trend.entity.TrendItem;
import com.init.kwave.trend.entity.TrendItemCategory;
import com.init.kwave.trend.entity.TrendItemSource;
import com.init.kwave.trend.entity.TrendItemStatus;
import com.init.kwave.trend.entity.TrendRejectReason;
import com.init.kwave.trend.repository.TrendItemCandidateRepository;
import com.init.kwave.trend.repository.TrendItemRepository;
import com.init.kwave.trend.repository.TrendItemSearchPointRepository;
import com.init.kwave.trend.repository.TrendItemTranslationRepository;
import com.init.kwave.trend.service.TrendArticlePicker;
import com.init.kwave.trend.service.TrendCandidateRescorer;
import com.init.kwave.trend.service.TrendCandidateService;
import com.init.kwave.trend.service.TrendCandidateService.ApprovedItem;
import com.init.kwave.trend.service.TrendCandidateWriter;
import com.init.kwave.trend.service.TrendCandidateWriter.Outcome;
import com.init.kwave.trend.service.TrendItemCsvImportService;
import com.init.kwave.trend.service.TrendItemExportService;
import com.init.kwave.trend.service.TrendItemService;
import com.init.kwave.trend.service.TrendSearchScorer;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// 후보 저장 → 승인·거절 → 자동 번역 → 내보내기·다시 적재를 H2 에서 실제 쿼리로 확인한다
@DataJpaTest(properties = {
        "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:trendcandidate;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password="
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class TrendCandidateFlowTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-18T00:00:00Z"), ZoneId.of("Asia/Seoul"));
    private static final LocalDate DAY1 = LocalDate.of(2026, 11, 17);
    private static final LocalDate DAY2 = LocalDate.of(2026, 11, 18);
    private static final Image IMAGE = new Image("File:A.jpg", "https://up/a.jpg", "Ann", "CC0", "https://c/A");

    @Autowired TestEntityManager em;
    @Autowired TrendItemCandidateRepository candidateRepository;
    @Autowired TrendItemRepository itemRepository;
    @Autowired TrendItemTranslationRepository translationRepository;
    @Autowired TrendItemSearchPointRepository pointRepository;
    @TempDir Path dir;

    private TrendCandidateWriter writer;
    private TrendCandidateService service;

    @BeforeEach
    void setUp() {
        writer = new TrendCandidateWriter(candidateRepository, itemRepository, new ObjectMapper());
        service = new TrendCandidateService(candidateRepository, itemRepository, translationRepository, writer, CLOCK);
    }

    @Test
    void 새_후보는_만들고_다시_잡히면_언급만_늘리며_근거는_링크로_합친다() {
        assertThat(writer.save(draft("치이카와", "ITEM"), evidence("a", "b"), Optional.of(IMAGE), null, DAY1)).isEqualTo(Outcome.CREATED);
        assertThat(writer.save(draft("치 이카와", "ITEM"), evidence("b", "c"), Optional.empty(), null, DAY2)).isEqualTo(Outcome.UPDATED);
        flushAndClear();

        TrendCandidateResponse candidate = service.getCandidates(TrendCandidateStatus.PENDING).get(0);
        // a, b 다음에 b, c → 새 기사는 c 하나라 3
        assertThat(candidate.mentionCount()).isEqualTo(3);
        assertThat(candidate.firstSeenOn()).isEqualTo(DAY1);
        assertThat(candidate.lastSeenOn()).isEqualTo(DAY2);
        assertThat(candidate.evidence()).extracting(TrendCandidateEvidence::url).containsExactly("https://b", "https://c", "https://a");
        assertThat(candidate.imageLicense()).isEqualTo("CC0");
        assertThat(candidate.searchKeywords()).containsExactly("치이카와", "검색어");
    }

    @Test
    void 이미_유행_아이템이면_건너뛰고_분류가_틀리면_저장하지_않는다() {
        itemRepository.save(TrendItem.builder().externalItemId("T0001").name("두쫀쿠").category(TrendItemCategory.FOOD)
                .searchKeywords("두쫀쿠").startedOn(DAY1).build());

        assertThat(writer.save(draft("두 쫀쿠", "FOOD"), evidence("a"), Optional.empty(), null, DAY1)).isEqualTo(Outcome.SKIPPED_EXISTING);
        assertThat(writer.save(draft("이상한 것", "DRINK"), evidence("a"), Optional.empty(), null, DAY1)).isEqualTo(Outcome.SKIPPED_INVALID);
        assertThat(candidateRepository.count()).isZero();
        assertThat(writer.knownNames().skip()).containsExactly("두쫀쿠");
        assertThat(writer.known("두쫀쿠")).isEqualTo(TrendCandidateWriter.Known.ITEM);
        assertThat(writer.known("치이카와")).isEqualTo(TrendCandidateWriter.Known.NEW);
    }

    @Test
    void 근거는_최대_10개만_남긴다() {
        List<String> urls = new ArrayList<>();
        for (int i = 0; i < 15; i++) urls.add("u" + i);
        writer.save(draft("치이카와", "ITEM"), evidence(urls.toArray(String[]::new)), Optional.empty(), null, DAY1);
        flushAndClear();

        assertThat(service.getCandidates(TrendCandidateStatus.PENDING).get(0).evidence()).hasSize(10);
    }

    @Test
    void 승인하면_고친_값으로_C_번호_아이템을_만들고_다시_검토할_수_없다() {
        writer.save(draft("치이카와", "ITEM"), evidence("a"), Optional.of(IMAGE), null, DAY1);
        Integer id = candidateRepository.findAll().get(0).getTrendItemCandidateId();

        ApprovedItem approved = service.register(id, new TrendCandidateApproveRequest(
                null, TrendItemCategory.MEME, null, null, "고친 설명", null, null, false, null));
        flushAndClear();

        TrendItem item = itemRepository.findById(approved.trendItemId()).orElseThrow();
        assertThat(item.getExternalItemId()).isEqualTo(String.format("C%04d", id));
        assertThat(item.getSource()).isEqualTo(TrendItemSource.CANDIDATE);
        assertThat(item.getCategory()).isEqualTo(TrendItemCategory.MEME);
        assertThat(item.getDescription()).isEqualTo("고친 설명");
        assertThat(item.getImageUrl()).isNull();
        assertThat(item.getStartedOn()).isEqualTo(DAY1);
        assertThat(item.getReferenceUrl()).isEqualTo("https://a");
        assertThat(item.getStatus()).isEqualTo(TrendItemStatus.ACTIVE);
        assertThat(service.getCandidates(TrendCandidateStatus.APPROVED)).extracting(TrendCandidateResponse::trendItemId)
                .containsExactly(approved.trendItemId());
        assertThatThrownBy(() -> service.register(id, TrendCandidateApproveRequest.asIs()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("이미 검토");
        assertThatThrownBy(() -> service.reject(id)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 이미_있는_아이템_이름으로_승인하면_거절하고_이미지는_기본으로_붙인다() {
        itemRepository.save(TrendItem.builder().externalItemId("T0001").name("두쫀쿠").category(TrendItemCategory.FOOD)
                .searchKeywords("두쫀쿠").startedOn(DAY1).build());
        writer.save(draft("생초코모찌", "FOOD"), evidence("a"), Optional.of(IMAGE), null, DAY1);
        Integer id = candidateRepository.findAll().get(0).getTrendItemCandidateId();

        assertThatThrownBy(() -> service.register(id, new TrendCandidateApproveRequest("두쫀쿠", null, null, null, null, null, null, null, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("이미 있습니다");
        em.clear();
        ApprovedItem approved = service.register(id, TrendCandidateApproveRequest.asIs());
        assertThat(itemRepository.findById(approved.trendItemId()).orElseThrow().getImageLicense()).isEqualTo("CC0");
    }

    @Test
    void 거절한_후보는_다시_잡혀도_거절_상태로_남는다() {
        writer.save(draft("샤넬 팝업", "PLACE"), evidence("a"), Optional.empty(), null, DAY1);
        Integer id = candidateRepository.findAll().get(0).getTrendItemCandidateId();
        service.reject(id);
        flushAndClear();

        assertThat(writer.save(draft("샤넬 팝업", "PLACE"), evidence("b"), Optional.empty(), null, DAY2)).isEqualTo(Outcome.UPDATED);
        flushAndClear();
        assertThat(service.getCandidates(TrendCandidateStatus.PENDING)).isEmpty();
        // 거절한 후보는 Gemini 에 건너뛸 이름으로, 대기 중 후보는 같은 이름으로 받을 이름으로 넘긴다
        writer.save(draft("치이카와", "ITEM"), evidence("c"), Optional.empty(), null, DAY2);
        flushAndClear();
        assertThat(writer.knownNames().skip()).containsExactly("샤넬 팝업");
        assertThat(writer.knownNames().pending()).containsExactly("치이카와");
        assertThat(service.getCandidates(TrendCandidateStatus.REJECTED)).extracting(TrendCandidateResponse::mentionCount)
                .containsExactly(2);
        // 같은 기사로 다시 잡히면 언급은 그대로
        writer.save(draft("샤넬 팝업", "PLACE"), evidence("a", "b"), Optional.empty(), null, DAY2);
        flushAndClear();
        assertThat(service.getCandidates(TrendCandidateStatus.REJECTED).get(0).mentionCount()).isEqualTo(2);
    }

    @Test
    void 자동_번역은_검수_전으로_표시되고_내보낸_CSV_를_다시_적재해도_표시가_남는다() throws IOException {
        writer.save(draft("치이카와", "ITEM"), evidence("a"), Optional.empty(), null, DAY1);
        Integer id = candidateRepository.findAll().get(0).getTrendItemCandidateId();
        ApprovedItem approved = service.register(id, TrendCandidateApproveRequest.asIs());
        service.saveMachineTranslations(approved.trendItemId(),
                Map.of("en", new TranslationDraft("Chiikawa", "A character", "I saw it")));
        flushAndClear();

        TrendItemService itemService = new TrendItemService(itemRepository, translationRepository, pointRepository);
        TrendItemResponse en = itemService.getItems(TrendItemStatus.ACTIVE, "en").get(0);
        assertThat(en.name()).isEqualTo("Chiikawa");
        assertThat(en.machineTranslated()).isTrue();

        TrendItemExportService export = new TrendItemExportService(itemRepository, translationRepository);
        String items = export.itemsCsv();
        String translations = export.translationsCsv();
        assertThat(items).startsWith("﻿item_id,name,").contains(String.format("C%04d,치이카와,", id));
        assertThat(translations).contains(String.format("C%04d,en,Chiikawa,A character,I saw it,Y", id));

        // 내보낸 CSV 를 그대로 다시 적재해도 검수 전 표시가 유지된다
        TrendItemCsvImportService importer = new TrendItemCsvImportService(itemRepository, translationRepository);
        Path itemsCsv = Files.writeString(dir.resolve("items.csv"), items, StandardCharsets.UTF_8);
        Path translationsCsv = Files.writeString(dir.resolve("tr.csv"), translations, StandardCharsets.UTF_8);
        assertThat(importer.importItems(itemsCsv).updated()).isEqualTo(1);
        assertThat(importer.importTranslations(translationsCsv).updated()).isEqualTo(1);
        flushAndClear();
        assertThat(itemService.getItems(TrendItemStatus.ACTIVE, "en").get(0).machineTranslated()).isTrue();
    }

    @Test
    void 기존_대기_후보_정리는_점수를_매겨_50_미만은_거절하고_못_구한_후보는_남긴다() {
        writer.save(draft("베스티", "PERSON"), evidence("a"), Optional.empty(), null, DAY1);
        writer.save(draft("K-뜨개", "MEME"), evidence("b"), Optional.empty(), null, DAY1);
        writer.save(draft("장애", "ITEM"), evidence("c"), Optional.empty(), null, DAY1);
        writer.save(draft("이미 점수", "ITEM"), evidence("d"), Optional.empty(), 120.0, DAY1);
        flushAndClear();
        NaverDataLabClient dataLab = mock(NaverDataLabClient.class);
        TrendSearchScorer scorer = mock(TrendSearchScorer.class);
        when(dataLab.isEnabled()).thenReturn(true);
        when(scorer.score(eq("베스티"), anyList())).thenReturn(Optional.of(873.9));
        when(scorer.score(eq("K-뜨개"), anyList())).thenReturn(Optional.of(0.0));
        when(scorer.score(eq("장애"), anyList())).thenReturn(Optional.empty());

        var result = new TrendCandidateRescorer(service, scorer, dataLab).rescorePending();
        flushAndClear();

        assertThat(result.checked()).isEqualTo(3);
        assertThat(result.kept()).isEqualTo(1);
        assertThat(result.rejected()).containsExactly("K-뜨개");
        assertThat(result.failed()).containsExactly("장애");
        // 대기 목록은 점수 높은 순, 점수 없는 후보는 맨 뒤
        assertThat(service.getCandidates(TrendCandidateStatus.PENDING)).extracting(TrendCandidateResponse::name)
                .containsExactly("베스티", "이미 점수", "장애");
        assertThat(service.getCandidates(TrendCandidateStatus.PENDING).get(0).searchScore()).isEqualByComparingTo("873.9");
        assertThat(service.getCandidates(TrendCandidateStatus.REJECTED)).extracting(TrendCandidateResponse::name)
                .containsExactly("K-뜨개");
    }

    @Test
    void 다시_잡힌_후보는_점수를_새로_구했을_때만_바꾼다() {
        writer.save(draft("베스티", "PERSON"), evidence("a"), Optional.empty(), 500.0, DAY1);
        writer.save(draft("베스티", "PERSON"), evidence("b"), Optional.empty(), null, DAY2);
        flushAndClear();
        assertThat(service.getCandidates(TrendCandidateStatus.PENDING).get(0).searchScore()).isEqualByComparingTo("500.0");

        writer.save(draft("베스티", "PERSON"), evidence("c"), Optional.empty(), 873.94, DAY2);
        flushAndClear();
        assertThat(service.getCandidates(TrendCandidateStatus.PENDING).get(0).searchScore()).isEqualByComparingTo("873.9");
    }

    @Test
    void AI_추천은_새_후보와_다시_잡힌_대기_후보에_저장되고_조건을_만족한_후보만_자동_승인_대상이다() {
        writer.save(draft("치이카와", "ITEM", review(TrendAiRecommendation.APPROVE, TrendAiConfidence.MEDIUM)),
                evidence("a"), Optional.empty(), 150.0, DAY1);
        writer.save(draft("말랑이", "ITEM", review(TrendAiRecommendation.APPROVE, TrendAiConfidence.HIGH)),
                evidence("b"), Optional.empty(), 150.0, DAY1);
        // 다음 날 다시 잡히면서 확신이 높아짐 → 이틀 언급 + 확신 높음
        writer.save(draft("치이카와", "ITEM", review(TrendAiRecommendation.APPROVE, TrendAiConfidence.HIGH)),
                evidence("c"), Optional.empty(), null, DAY2);
        flushAndClear();
        // 두 후보 모두 대표 기사가 확인됨 (자동 승인 조건 4)
        for (String name : List.of("치이카와", "말랑이")) {
            service.saveArticleReview(candidateRepository.findByNormalizedName(name).orElseThrow().getTrendItemCandidateId(),
                    TrendArticlePicker.Result.found("https://news/" + name, name + " 열풍", "주제 기사",
                            TrendDescriptionVerdict.SUPPORTED, List.of(), false));
        }
        flushAndClear();

        assertThat(service.getCandidates(TrendCandidateStatus.PENDING)).filteredOn(c -> c.name().equals("치이카와"))
                .singleElement().satisfies(c -> {
                    assertThat(c.aiConfidence()).isEqualTo(TrendAiConfidence.HIGH);
                    assertThat(c.aiReason()).isEqualTo("이유");
                });
        // 말랑이는 하루만 언급돼 대기
        assertThat(service.autoApprovable()).extracting(TrendCandidateService.AutoApprovable::name).containsExactly("치이카와");

        Integer id = service.autoApprovable().get(0).candidateId();
        service.register(id, TrendCandidateApproveRequest.asIs(), true);
        flushAndClear();
        assertThat(service.getCandidates(TrendCandidateStatus.APPROVED)).singleElement()
                .satisfies(c -> assertThat(c.autoApproved()).isTrue());
    }

    @Test
    void 내리면_아이템은_공개_API_와_내보내기에서_빠지고_후보는_승인_후_내림으로_거절된다() {
        writer.save(draft("치이카와", "ITEM"), evidence("a"), Optional.empty(), null, DAY1);
        Integer id = candidateRepository.findAll().get(0).getTrendItemCandidateId();
        ApprovedItem approved = service.register(id, TrendCandidateApproveRequest.asIs(), true);
        flushAndClear();

        TrendCandidateResponse withdrawn = service.withdraw(id);
        flushAndClear();

        assertThat(withdrawn.status()).isEqualTo(TrendCandidateStatus.REJECTED);
        assertThat(withdrawn.rejectReason()).isEqualTo(TrendRejectReason.WITHDRAWN);
        assertThat(itemRepository.findById(approved.trendItemId()).orElseThrow().getStatus()).isEqualTo(TrendItemStatus.HIDDEN);
        TrendItemService itemService = new TrendItemService(itemRepository, translationRepository, pointRepository);
        assertThat(itemService.getItems(TrendItemStatus.ACTIVE, "en")).isEmpty();
        assertThatThrownBy(() -> itemService.getItem(approved.trendItemId(), "en")).isInstanceOf(EntityNotFoundException.class);
        assertThat(new TrendItemExportService(itemRepository, translationRepository).itemsCsv()).doesNotContain("치이카와");
        // 같은 이름은 다시 후보로 올리지 않고, 두 번 내릴 수 없다
        assertThat(writer.knownNames().skip()).contains("치이카와");
        assertThatThrownBy(() -> service.withdraw(id)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("승인한 후보만");
    }

    @Test
    void 거절_이유는_사람이_고를_수_있는_값만_받는다() {
        writer.save(draft("샤넬 팝업", "PLACE"), evidence("a"), Optional.empty(), null, DAY1);
        writer.save(draft("K-뜨개", "MEME"), evidence("b"), Optional.empty(), null, DAY1);
        flushAndClear();
        Integer chanel = candidateRepository.findByNormalizedName("샤넬팝업").orElseThrow().getTrendItemCandidateId();
        Integer knit = candidateRepository.findByNormalizedName("k-뜨개").orElseThrow().getTrendItemCandidateId();

        assertThat(service.reject(chanel, TrendRejectReason.AD).rejectReason()).isEqualTo(TrendRejectReason.AD);
        assertThatThrownBy(() -> service.reject(knit, TrendRejectReason.WITHDRAWN)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.reject(knit, TrendRejectReason.LOW_SEARCH)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 판단_예시는_사람이_한_승인_거절_내림만_최근_순으로_최대_30건_넘긴다() {
        writer.save(draft("직접 승인", "ITEM"), evidence("a"), Optional.empty(), null, DAY1);
        writer.save(draft("자동 승인", "ITEM"), evidence("b"), Optional.empty(), null, DAY1);
        writer.save(draft("광고", "PLACE"), evidence("c"), Optional.empty(), null, DAY1);
        writer.save(draft("검색 미달", "MEME"), evidence("d"), Optional.empty(), null, DAY1);
        writer.save(draft("내린 것", "FOOD"), evidence("e"), Optional.empty(), null, DAY1);
        flushAndClear();
        service.register(idOf("직접승인"), TrendCandidateApproveRequest.asIs(), false);
        service.register(idOf("자동승인"), TrendCandidateApproveRequest.asIs(), true);
        service.reject(idOf("광고"), TrendRejectReason.AD);
        service.applyScore(idOf("검색미달"), 10.0);
        service.register(idOf("내린것"), TrendCandidateApproveRequest.asIs(), true);
        service.withdraw(idOf("내린것"));
        flushAndClear();

        List<Judgment> history = writer.knownNames().history();

        // 검토 시각이 같으면 나중 후보가 앞. 자동 승인·검색량 미달 자동 거절은 빠진다
        assertThat(history).extracting(Judgment::name).containsExactly("내린 것", "광고", "직접 승인");
        assertThat(history.get(0).rejectReason()).isEqualTo("WITHDRAWN");
        assertThat(history.get(1).decision()).isEqualTo("REJECTED");
        assertThat(history.get(2).decision()).isEqualTo("APPROVED");
        assertThat(history.get(2).description()).isEqualTo("설명");

        for (int i = 0; i < 31; i++) {
            writer.save(draft("거절" + i, "MEME"), evidence("r" + i), Optional.empty(), null, DAY1);
        }
        flushAndClear();
        candidateRepository.findAll().stream().filter(c -> c.getName().startsWith("거절"))
                .forEach(c -> service.reject(c.getTrendItemCandidateId(), TrendRejectReason.NOT_TREND));
        flushAndClear();
        assertThat(writer.knownNames().history()).hasSize(30).first()
                .satisfies(j -> assertThat(j.name()).isEqualTo("거절30"));
    }

    private Integer idOf(String normalizedName) {
        return candidateRepository.findByNormalizedName(normalizedName).orElseThrow().getTrendItemCandidateId();
    }

    private static AiReview review(TrendAiRecommendation recommendation, TrendAiConfidence confidence) {
        return new AiReview(recommendation, confidence, "이유");
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    private static CandidateDraft draft(String name, String category) {
        return draft(name, category, null);
    }

    private static CandidateDraft draft(String name, String category, AiReview review) {
        return new CandidateDraft(name, category, "romanized", List.of(name.replace(" ", ""), "검색어"), "설명", "예문",
                "yemun", "query", List.of(0), review);
    }

    private static List<TrendCandidateEvidence> evidence(String... ids) {
        return java.util.Arrays.stream(ids).map(id -> new TrendCandidateEvidence("NAVER_NEWS", "기사 " + id, "https://" + id)).toList();
    }
}
