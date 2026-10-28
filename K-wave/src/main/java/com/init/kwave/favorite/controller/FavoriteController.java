package com.init.kwave.favorite.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.favorite.dto.FavoriteRequest;
import com.init.kwave.favorite.dto.FavoriteResponse;
import com.init.kwave.favorite.service.FavoriteService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// 로그인한 사용자의 찜. 전부 Bearer 토큰이 필요하고, userId 는 JwtAuthenticationFilter 가 심어둔 인증정보에서 꺼낸다
@RestController
@Tag(name = "찜", description = "사용자 찜(즐겨찾기)")
@RequestMapping("/api/v1/favorites")
@RequiredArgsConstructor
public class FavoriteController {

    private static final int MAX_PAGE_SIZE = 50;

    private final FavoriteService favoriteService;

    // 찜 추가. 이미 찜한 콘텐츠면 다시 찜한 것으로 갱신한다
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping
    public ResponseEntity<ApiResponse<Void>> addFavorite(
            @AuthenticationPrincipal Integer userId,
            @Valid @RequestBody FavoriteRequest request
    ) {
        favoriteService.addFavorite(userId, request.contentId());
        return ResponseEntity.ok(ApiResponse.ok(null, "찜 완료"));
    }

    @SecurityRequirement(name = "bearerAuth")
    @DeleteMapping("/{contentId}")
    public ResponseEntity<ApiResponse<Void>> removeFavorite(
            @AuthenticationPrincipal Integer userId,
            @PathVariable Integer contentId
    ) {
        favoriteService.removeFavorite(userId, contentId);
        return ResponseEntity.ok(ApiResponse.ok(null, "찜 해제 완료"));
    }

    // 내 찜 목록 (최근 찜한 순)
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping
    public ResponseEntity<ApiResponse<Page<FavoriteResponse>>> getFavorites(
            @AuthenticationPrincipal Integer userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(page, clampSize(size));
        return ResponseEntity.ok(ApiResponse.ok(favoriteService.getFavorites(userId, pageable)));
    }

    // size 가 1 미만이면 400, 50 을 넘으면 50 으로 맞춘다
    private int clampSize(int size) {
        if (size < 1) {
            throw new IllegalArgumentException("size 는 1 이상이어야 합니다");
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }
}
