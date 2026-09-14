package com.init.kwave.auth.service;

import com.init.kwave.auth.dto.SignupRequest;
import com.init.kwave.auth.dto.SignupResponse;
import com.init.kwave.auth.entity.AppUser;
import com.init.kwave.auth.repository.AppUserRepository;
import com.init.kwave.common.exception.DuplicateResourceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthService {

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;

    // 회원가입: 아이디·이메일 중복을 확인하고 비밀번호를 해시해 저장한다
    @Transactional
    public SignupResponse signup(SignupRequest request) {
        if (appUserRepository.existsByUsername(request.username())) {
            throw new DuplicateResourceException("이미 사용 중인 아이디입니다: " + request.username());
        }
        if (appUserRepository.existsByEmail(request.email())) {
            throw new DuplicateResourceException("이미 사용 중인 이메일입니다: " + request.email());
        }

        AppUser appUser = appUserRepository.save(AppUser.builder()
                .username(request.username())
                .password(passwordEncoder.encode(request.password()))
                .name(request.name())
                .email(request.email())
                .build());

        log.info("회원가입 완료: userId={}, username={}", appUser.getUserId(), appUser.getUsername());
        return SignupResponse.from(appUser);
    }
}
