package com.init.kwave.video.controller;

import com.init.kwave.common.response.ApiResponse;
import com.init.kwave.video.dto.ActorProfileResponse;
import com.init.kwave.video.service.ActorService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/actors")
@RequiredArgsConstructor
public class ActorController {

    private final ActorService actorService;

    // 배우 프로필을 조회한다
    @GetMapping("/{actorId}")
    public ResponseEntity<ApiResponse<ActorProfileResponse>> getActorProfile(
            @PathVariable Integer actorId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(actorService.getActorProfile(actorId)));
    }
}
