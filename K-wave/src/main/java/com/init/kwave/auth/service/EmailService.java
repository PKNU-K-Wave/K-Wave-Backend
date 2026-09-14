package com.init.kwave.auth.service;

import com.init.kwave.auth.entity.EmailVerification;
import com.init.kwave.auth.repository.EmailVerificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {

    private static final long EXPIRATION_MINUTES = 5;

    private final EmailVerificationRepository emailVerificationRepository;
    private final JavaMailSender mailSender;
    private final SecureRandom random = new SecureRandom();

    // 인증코드를 발급해 DB에 저장하고 이메일로 발송한다.
    // 같은 email+purpose 로 이전에 발급된(아직 미인증) 코드는 무효화(삭제)하고 새로 교체한다.
    @Transactional
    public void sendCode(String email, String purpose) {
        List<EmailVerification> previous =
                emailVerificationRepository.findByEmailAndPurposeAndVerifiedFalse(email, purpose);
        emailVerificationRepository.deleteAll(previous);

        String code = generateCode();
        emailVerificationRepository.save(EmailVerification.builder()
                .email(email)
                .code(code)
                .purpose(purpose)
                .expiresAt(LocalDateTime.now().plusMinutes(EXPIRATION_MINUTES))
                .build());

        sendEmail(email, code);
        log.info("인증코드 발송 완료: email={}, purpose={}", email, purpose);
    }

    // 인증코드를 확인한다. 일치하는(아직 미사용) 코드가 없거나 만료됐으면 400.
    // 성공하면 verified=true 로 표시해 1회용으로 소진한다 (같은 코드로 재확인 불가)
    @Transactional
    public void verifyCode(String email, String code, String purpose) {
        EmailVerification verification = emailVerificationRepository
                .findByEmailAndPurposeAndCodeAndVerifiedFalse(email, purpose, code)
                .orElseThrow(() -> new IllegalArgumentException("코드가 일치하지 않습니다"));

        if (verification.isExpired()) {
            throw new IllegalArgumentException("코드가 만료됐습니다");
        }

        verification.markVerified();
        log.info("이메일 인증 완료: email={}, purpose={}", email, purpose);
    }

    // 000000 ~ 999999 범위의 6자리 코드를 생성한다
    private String generateCode() {
        int number = random.nextInt(1_000_000);
        return String.format("%06d", number);
    }

    private void sendEmail(String to, String code) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(to);
        message.setSubject("[K-Wave] 인증코드");
        message.setText("인증코드: " + code + "\n5분 이내에 입력해 주세요.");
        mailSender.send(message);
    }
}
