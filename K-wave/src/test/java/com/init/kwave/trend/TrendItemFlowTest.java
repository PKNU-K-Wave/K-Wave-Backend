package com.init.kwave.trend;

import com.init.kwave.trend.dto.TrendItemDetailResponse;
import com.init.kwave.trend.dto.TrendItemImportResult;
import com.init.kwave.trend.dto.TrendItemResponse;
import com.init.kwave.trend.entity.TrendBadge;
import com.init.kwave.trend.entity.TrendItem;
import com.init.kwave.trend.entity.TrendItemSearchPoint;
import com.init.kwave.trend.entity.TrendItemStatus;
import com.init.kwave.trend.repository.TrendItemRepository;
import com.init.kwave.trend.repository.TrendItemSearchPointRepository;
import com.init.kwave.trend.repository.TrendItemTranslationRepository;
import com.init.kwave.trend.service.TrendBadgeCalculator;
import com.init.kwave.trend.service.TrendItemCsvImportService;
import com.init.kwave.trend.service.TrendItemService;
import com.init.kwave.trend.service.TrendItemTrendWriter;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// CSV 적재 → 검색 추이 저장 → 조회를 H2 에서 실제 쿼리로 확인한다
@DataJpaTest(properties = {
        "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:trenditem;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password="
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class TrendItemFlowTest {

    private static final String ITEM_HEADER = "item_id,name,name_romanized,category,search_keywords,description,example,"
            + "example_romanized,reference_url,image_url,image_author,image_license,image_source_url,started_on\n";
    private static final LocalDate UPDATED = LocalDate.of(2026, 11, 15);

    @Autowired TestEntityManager em;
    @Autowired TrendItemRepository itemRepository;
    @Autowired TrendItemTranslationRepository translationRepository;
    @Autowired TrendItemSearchPointRepository pointRepository;
    @TempDir Path dir;

    private TrendItemCsvImportService importer;
    private TrendItemTrendWriter writer;
    private TrendItemService service;

    @BeforeEach
    void setUp() {
        importer = new TrendItemCsvImportService(itemRepository, translationRepository);
        writer = new TrendItemTrendWriter(itemRepository, pointRepository);
        service = new TrendItemService(itemRepository, translationRepository, pointRepository);
    }

    @Test
    void 아이템_CSV_는_다시_적재하면_덮어쓰고_잘못된_행은_이유와_함께_건너뛴다() throws IOException {
        TrendItemImportResult first = importer.importItems(csv("items.csv", ITEM_HEADER
                + "T0001,두쫀쿠,Dujjonku,food,두쫀쿠|두바이쫀득쿠키,설명,예문,ex,https://ref,,,,,2026-01-01\n"
                + "T0002,잘못,,DRINK,잘못,,,,,,,,,2026-01-01\n"
                + "T0003,날짜,,ITEM,날짜,,,,,,,,,2026/01/01\n"
                + "T0004,,,ITEM,이름없음,,,,,,,,,2026-01-01\n"));
        TrendItemImportResult second = importer.importItems(csv("items2.csv", ITEM_HEADER
                + "T0001,두쫀쿠,Dujjonku,FOOD,두쫀쿠,바뀐 설명,예문,ex,https://ref,,,,,2026-01-05\n"));

        assertThat(first.inserted()).isEqualTo(1);
        assertThat(first.skipped()).hasSize(3)
                .anyMatch(reason -> reason.startsWith("T0002") && reason.contains("category"))
                .anyMatch(reason -> reason.startsWith("T0003") && reason.contains("started_on"))
                .anyMatch(reason -> reason.startsWith("T0004") && reason.contains("name"));
        assertThat(second.updated()).isEqualTo(1);
        TrendItem item = itemRepository.findByExternalItemId("T0001").orElseThrow();
        assertThat(item.getDescription()).isEqualTo("바뀐 설명");
        assertThat(item.keywords()).containsExactly("두쫀쿠");
        assertThat(item.getStatus()).isEqualTo(TrendItemStatus.ACTIVE);
    }

    @Test
    void 번역_CSV_는_en_ja_zh_만_받고_아이템이_없으면_건너뛴다() throws IOException {
        importer.importItems(csv("items.csv", ITEM_HEADER + "T0001,두쫀쿠,Dujjonku,FOOD,두쫀쿠,설명,예문,ex,,,,,,2026-01-01\n"));

        TrendItemImportResult result = importer.importTranslations(csv("tr.csv",
                "item_id,language,name,description,example_meaning\n"
                        + "T0001,EN,Dujjonku (Dubai chewy cookie),Short for...,Have you tried it?\n"
                        + "T0001,ko,두쫀쿠,,\n"
                        + "T0009,ja,なし,,\n"));

        assertThat(result.inserted()).isEqualTo(1);
        assertThat(result.skipped()).hasSize(2);
        TrendItemDetailResponse en = service.getItem(itemId("T0001"), "en");
        assertThat(en.item().name()).isEqualTo("Dujjonku (Dubai chewy cookie)");
        assertThat(en.item().resolvedLanguage()).isEqualTo("en");
        assertThat(en.item().exampleMeaning()).isEqualTo("Have you tried it?");
        assertThat(en.item().example()).isEqualTo("예문");
        // 번역이 없는 언어는 한국어
        TrendItemDetailResponse ja = service.getItem(itemId("T0001"), "ja");
        assertThat(ja.item().name()).isEqualTo("두쫀쿠");
        assertThat(ja.item().resolvedLanguage()).isEqualTo("ko");
        assertThat(ja.item().exampleMeaning()).isNull();
    }

    @Test
    void 검색_추이를_다시_저장하면_통째로_바뀌고_카드에는_최근_8주만_나간다() throws IOException {
        importer.importItems(csv("items.csv", ITEM_HEADER + "T0005,대방어,,FOOD,대방어,,,,,,,,,2026-11-01\n"));
        Integer id = itemId("T0005");

        writer.save(id, points(id, 3), new TrendBadgeCalculator.Result(TrendBadge.STEADY, TrendItemStatus.ACTIVE), UPDATED);
        writer.save(id, points(id, 10), new TrendBadgeCalculator.Result(TrendBadge.RISING, TrendItemStatus.ACTIVE), UPDATED);
        em.flush();
        em.clear();

        TrendItemDetailResponse detail = service.getItem(id, "ko");
        assertThat(detail.searchTrend()).hasSize(10);
        assertThat(detail.item().recentRatios()).hasSize(8);
        assertThat(detail.item().recentRatios().get(7)).isEqualByComparingTo("10");
        assertThat(detail.item().badge()).isEqualTo(TrendBadge.RISING);
        assertThat(detail.item().trendUpdatedOn()).isEqualTo(UPDATED);
    }

    @Test
    void 유행_중은_급상승부터_유행_지난_아이템은_따로_나온다() throws IOException {
        importer.importItems(csv("items.csv", ITEM_HEADER
                + "T0001,두쫀쿠,,FOOD,두쫀쿠,,,,,,,,,2026-01-01\n"
                + "T0002,한정선,,FOOD,한정선,,,,,,,,,2026-09-01\n"
                + "T0003,말랑이,,ITEM,말랑이,,,,,,,,,2026-01-02\n"
                + "T0005,대방어,,FOOD,대방어,,,,,,,,,2026-11-01\n"));
        apply("T0001", TrendBadge.FADING, TrendItemStatus.PAST);
        apply("T0002", TrendBadge.STEADY, TrendItemStatus.ACTIVE);
        apply("T0005", TrendBadge.RISING, TrendItemStatus.ACTIVE);
        em.flush();
        em.clear();

        assertThat(service.getItems(TrendItemStatus.ACTIVE, "ko")).extracting(TrendItemResponse::nameKo)
                .containsExactly("대방어", "한정선", "말랑이");
        assertThat(service.getItems(TrendItemStatus.PAST, "ko")).extracting(TrendItemResponse::nameKo)
                .containsExactly("두쫀쿠");
        assertThatThrownBy(() -> service.getItem(999, "ko")).isInstanceOf(EntityNotFoundException.class);
    }

    private void apply(String externalId, TrendBadge badge, TrendItemStatus status) {
        Integer id = itemId(externalId);
        writer.save(id, List.of(), new TrendBadgeCalculator.Result(badge, status), UPDATED);
    }

    private Integer itemId(String externalId) {
        return itemRepository.findByExternalItemId(externalId).orElseThrow().getTrendItemId();
    }

    private static List<TrendItemSearchPoint> points(Integer id, int weeks) {
        List<TrendItemSearchPoint> points = new ArrayList<>();
        for (int i = 1; i <= weeks; i++) {
            points.add(new TrendItemSearchPoint(id, LocalDate.of(2026, 9, 7).plusWeeks(i), BigDecimal.valueOf(i)));
        }
        return points;
    }

    private Path csv(String name, String content) throws IOException {
        Path path = dir.resolve(name);
        Files.writeString(path, "﻿" + content, StandardCharsets.UTF_8);
        return path;
    }
}
