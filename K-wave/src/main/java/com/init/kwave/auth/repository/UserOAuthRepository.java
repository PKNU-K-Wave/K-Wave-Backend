package com.init.kwave.auth.repository;

import com.init.kwave.auth.entity.OAuthProvider;
import com.init.kwave.auth.entity.UserOAuth;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserOAuthRepository extends JpaRepository<UserOAuth, Integer> {

    Optional<UserOAuth> findByProviderAndProviderUserId(OAuthProvider provider, String providerUserId);
}
