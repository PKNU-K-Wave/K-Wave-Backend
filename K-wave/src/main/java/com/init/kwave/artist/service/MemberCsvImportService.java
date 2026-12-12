package com.init.kwave.artist.service;

import com.init.kwave.artist.dto.MemberImportResult;
import com.init.kwave.artist.entity.Artist;
import com.init.kwave.artist.entity.Member;
import com.init.kwave.artist.repository.ArtistRepository;
import com.init.kwave.artist.repository.MemberRepository;
import com.opencsv.CSVReaderHeaderAware;
import com.opencsv.exceptions.CsvValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class MemberCsvImportService {

    private final ArtistRepository artistRepository;
    private final MemberRepository memberRepository;

    // k_music_member.csv 를 적재한다. 아티스트 안에서 이름으로 멤버를 찾아 있으면 덮어쓰고 없으면 만든다.
    // CSV 에 나온 아티스트의 멤버 중 CSV 에 없는 멤버는 지워서, 재적재하면 CSV 와 똑같아지게 한다.
    // 멤버가 생긴 아티스트가 솔로로 들어가 있으면 그룹으로 바꾼다.
    // solo_artist_id 가 있으면 그 솔로 아티스트와 잇고, 비어 있으면 연결을 끊는다 (열이 없는 예전 CSV 도 그대로 적재된다)
    @Transactional
    public MemberImportResult importMemberCsv(Path csvPath) {
        Map<String, Artist> artists = artistRepository.findAll().stream()
                .collect(Collectors.toMap(Artist::getExternalArtistId, Function.identity()));

        int total = 0;
        int skippedNoArtist = 0;
        int skippedInvalid = 0;
        Map<Artist, List<Map<String, String>>> rowsByArtist = new LinkedHashMap<>();
        for (Map<String, String> row : read(csvPath)) {
            total++;
            String externalArtistId = text(row, "artist_id");
            if (externalArtistId == null || text(row, "name") == null) {
                skippedInvalid++;
                continue;
            }
            Artist artist = artists.get(externalArtistId);
            if (artist == null) {
                skippedNoArtist++;
                continue;
            }
            rowsByArtist.computeIfAbsent(artist, a -> new ArrayList<>()).add(row);
        }

        int inserted = 0;
        int updated = 0;
        int deleted = 0;
        int markedAsGroup = 0;
        int soloLinked = 0;
        int soloSkipped = 0;
        for (Map.Entry<Artist, List<Map<String, String>>> entry : rowsByArtist.entrySet()) {
            Artist artist = entry.getKey();
            Map<String, Member> existing = memberRepository.findByArtistArtistId(artist.getArtistId()).stream()
                    .collect(Collectors.toMap(Member::getName, Function.identity(), (a, b) -> a));
            Set<String> names = new HashSet<>();
            int position = 0;
            for (Map<String, String> row : entry.getValue()) {
                position++;
                String name = text(row, "name");
                if (!names.add(name)) {
                    // 같은 아티스트에 같은 이름이 두 번 나오면 뒤 행은 건너뛴다
                    skippedInvalid++;
                    continue;
                }
                Member.Details details = details(row, position);
                String soloArtistId = text(row, "solo_artist_id");
                Artist soloArtist = soloArtist(soloArtistId, artist, artists, rowsByArtist.keySet());
                if (soloArtist != null) {
                    soloLinked++;
                } else if (soloArtistId != null) {
                    soloSkipped++;
                }
                Member member = existing.get(name);
                if (member != null) {
                    member.update(details);
                    member.linkSoloArtist(soloArtist);
                    updated++;
                } else {
                    Member created = Member.builder().artist(artist).name(name).details(details).build();
                    created.linkSoloArtist(soloArtist);
                    memberRepository.save(created);
                    inserted++;
                }
            }
            List<Member> removed = existing.values().stream().filter(m -> !names.contains(m.getName())).toList();
            if (!removed.isEmpty()) {
                memberRepository.deleteAll(removed);
                deleted += removed.size();
            }
            if (!Boolean.TRUE.equals(artist.getIsGroup())) {
                artist.markAsGroup();
                markedAsGroup++;
            }
        }

        MemberImportResult result = new MemberImportResult(
                total, inserted, updated, deleted, markedAsGroup, skippedNoArtist, skippedInvalid, soloLinked, soloSkipped);
        log.info("멤버 적재 완료: {}", result);
        return result;
    }

    // 솔로 아티스트로 이을 수 있는 아티스트. 모르는 ID, 자기 그룹, 그룹(멤버가 있는 아티스트)이면 잇지 않는다
    private static Artist soloArtist(String externalId, Artist group, Map<String, Artist> artists, Set<Artist> groups) {
        Artist solo = externalId == null ? null : artists.get(externalId);
        if (solo == null || solo == group || groups.contains(solo) || Boolean.TRUE.equals(solo.getIsGroup())) {
            return null;
        }
        return solo;
    }

    // member_order 가 비었으면 CSV 안 순서를 쓴다
    private static Member.Details details(Map<String, String> row, int position) {
        String order = text(row, "member_order");
        return new Member.Details(
                text(row, "name_en"),
                order == null ? position : new BigDecimal(order).intValue(),
                "Y".equalsIgnoreCase(text(row, "is_former")),
                text(row, "photo_url"),
                text(row, "photo_source"),
                text(row, "photo_author"),
                text(row, "photo_license"),
                text(row, "photo_page"));
    }

    // 머리글 기준으로 모든 행을 읽는다 (UTF-8 BOM 은 건너뛴다)
    private static List<Map<String, String>> read(Path csvPath) {
        List<Map<String, String>> rows = new ArrayList<>();
        try (BufferedReader br = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            br.mark(1);
            if (br.read() != 0xFEFF) {
                br.reset();
            }
            try (CSVReaderHeaderAware reader = new CSVReaderHeaderAware(br)) {
                Map<String, String> row;
                while ((row = reader.readMap()) != null) {
                    rows.add(row);
                }
            }
        } catch (IOException | CsvValidationException e) {
            throw new IllegalArgumentException("CSV 읽기 실패: " + csvPath, e);
        }
        return rows;
    }

    private static String text(Map<String, String> row, String column) {
        String value = row.get(column);
        return value == null || value.isBlank() ? null : value.trim();
    }
}
