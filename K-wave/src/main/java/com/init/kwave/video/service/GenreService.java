package com.init.kwave.video.service;

import com.init.kwave.video.dto.GenreResponse;
import com.init.kwave.video.entity.GenreCode;
import com.init.kwave.video.repository.GenreCodeRepository;
import com.init.kwave.video.repository.GenreCountRow;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

// 공통 장르 코드 목록을 제공하고, 요청의 장르 값(코드 또는 원본 이름)을 원본 장르 이름으로 풀어 준다
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GenreService {

    private final GenreCodeRepository genreCodeRepository;

    // 장르 필터 칩 목록: 해당 type 에 영상이 있는 코드만, 표시 순서대로
    public List<GenreResponse> listGenres(String type, String language) {
        Map<String, Long> counts = genreCodeRepository.countVideosByCode(type).stream()
                .collect(Collectors.toMap(GenreCountRow::getCode, GenreCountRow::getCount));
        return genreCodeRepository.findAll().stream()
                .sorted(Comparator.comparing(GenreCode::getSortOrder))
                .filter(code -> counts.getOrDefault(code.getCode(), 0L) > 0)
                .map(code -> new GenreResponse(code.getCode(), code.nameFor(language), counts.get(code.getCode())))
                .toList();
    }

    // 요청의 장르 값들을 원본 장르 이름 집합으로 바꾼다.
    // 공통 코드(ACTION)나 어느 언어의 장르 이름(액션, Action, 动作)이면 그 코드에 연결된 원본 이름들, 둘 다 아니면 그 이름 그대로
    public Set<String> resolveGenreNames(List<String> genres) {
        Set<String> names = new HashSet<>();
        List<String> codes = new ArrayList<>();
        for (String genre : genres) {
            String value = genre.trim();
            List<String> matched = toCodes(value);
            if (!matched.isEmpty()) {
                codes.addAll(matched);
            } else if (!value.isEmpty()) {
                names.add(value);
            }
        }
        if (!codes.isEmpty()) {
            names.addAll(genreCodeRepository.findGenreNamesByCodes(codes));
        }
        return names;
    }

    // 값이 공통 코드면 그 코드, 아니면 같은 이름을 가진 코드들
    private List<String> toCodes(String value) {
        String code = value.toUpperCase(Locale.ROOT);
        if (genreCodeRepository.existsById(code)) {
            return List.of(code);
        }
        return genreCodeRepository.findCodesByAnyName(value);
    }
}
