package com.init.kwave.auth.repository;

import com.init.kwave.auth.entity.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Integer> {

    Optional<RefreshToken> findByToken(String token);

    // 비밀번호 재설정 시 기존 로그인 세션(다른 기기 포함)을 전부 끊기 위해 사용한다
    void deleteByUserId(Integer userId);
}
