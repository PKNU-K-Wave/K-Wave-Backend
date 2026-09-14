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

    // 아이디찾기/비밀번호찾기에서 "이메일 인증을 통과했는지" 확인한다.
    // findFirst 를 쓰는 이유: 과거에 여러 번 인증 통과 이력이 쌓여 있어도 하나만 집어 쓰고 소진하면 되기 때문
    Optional<EmailVerification> findFirstByEmailAndPurposeAndVerifiedTrue(String email, String purpose);
}
