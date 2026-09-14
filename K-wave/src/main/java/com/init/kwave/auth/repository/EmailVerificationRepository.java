package com.init.kwave.auth.repository;

import com.init.kwave.auth.entity.EmailVerification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EmailVerificationRepository extends JpaRepository<EmailVerification, Integer> {

    // 같은 email+purpose 로 이전에 발급된(아직 인증 안 된) 코드들을 찾는다 (재요청 시 무효화용)
    List<EmailVerification> findByEmailAndPurposeAndVerifiedFalse(String email, String purpose);
}
