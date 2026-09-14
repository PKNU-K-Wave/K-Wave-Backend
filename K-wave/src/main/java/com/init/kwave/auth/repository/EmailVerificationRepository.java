package com.init.kwave.auth.repository;

import com.init.kwave.auth.entity.EmailVerification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EmailVerificationRepository extends JpaRepository<EmailVerification, Integer> {

    // 같은 email+purpose 로 이전에 발급된(아직 인증 안 된) 코드들을 찾는다 (재요청 시 무효화용)
    List<EmailVerification> findByEmailAndPurposeAndVerifiedFalse(String email, String purpose);

    // 인증 확인용 조회. verifiedFalse 조건으로 이미 쓴 코드(1회용 소진)는 자동으로 제외된다
    Optional<EmailVerification> findByEmailAndPurposeAndCodeAndVerifiedFalse(
            String email, String purpose, String code);
}
