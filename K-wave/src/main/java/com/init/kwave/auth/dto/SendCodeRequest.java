package com.init.kwave.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record SendCodeRequest(
        @NotBlank(message = "이메일은 필수입니다")
        @Email(message = "이메일 형식이 올바르지 않습니다")
        String email,

        @NotBlank(message = "purpose는 필수입니다")
        @Pattern(regexp = "^(FIND_ID|RESET_PW)$", message = "purpose는 FIND_ID 또는 RESET_PW여야 합니다")
        String purpose
) {
}
