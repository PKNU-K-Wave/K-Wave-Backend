package com.init.kwave.auth.dto;

import com.init.kwave.auth.entity.AppUser;

public record SignupResponse(
        Integer userId,
        String username,
        String name,
        String email
) {
    public static SignupResponse from(AppUser appUser) {
        return new SignupResponse(
                appUser.getUserId(),
                appUser.getUsername(),
                appUser.getName(),
                appUser.getEmail()
        );
    }
}
