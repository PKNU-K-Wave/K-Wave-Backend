package com.init.kwave.auth.repository;

import com.init.kwave.auth.entity.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserRepository extends JpaRepository<AppUser, Integer> {

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);
}
