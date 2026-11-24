package com.init.kwave.video.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.video.dto.ActorProfileResponse;
import com.init.kwave.video.dto.FilmographyItemResponse;
import com.init.kwave.video.service.ActorService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "배우", description = "배우 정보와 필모그래피")
@RequestMapping("/api/v1/actors")
@RequiredArgsConstructor
public class ActorController {

    private final ActorService actorService;

    // 배우 프로필을 조회한다. 이름은 요청 언어 (lang 기본 en, 번역이 없으면 원문)
    @GetMapping("/{actorId}")
    public ResponseEntity<ApiResponse<ActorProfileResponse>> getActorProfile(
            @PathVariable Integer actorId,
            @RequestParam(required = false) String lang
    ) {
        return ResponseEntity.ok(ApiResponse.ok(actorService.getActorProfile(actorId, VideoRequestParams.language(lang))));
    }

    // 배우의 출연작 목록을 조회한다
    @GetMapping("/{actorId}/filmography")
    public ResponseEntity<ApiResponse<List<FilmographyItemResponse>>> getFilmography(
            @PathVariable Integer actorId,
            @RequestParam(required = false) String lang
    ) {
        return ResponseEntity.ok(ApiResponse.ok(actorService.getFilmography(actorId, VideoRequestParams.language(lang))));
    }
}
