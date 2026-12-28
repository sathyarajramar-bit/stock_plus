package com.stockpulse.auth.dto;

import com.stockpulse.auth.validation.ValidPassword;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @Schema(example = "asha@example.com")
        @NotBlank @Email @Size(max = 254) String email,

        @Schema(description = "8 to 72 characters with at least one letter and one digit")
        @ValidPassword String password,

        @Schema(example = "Asha Rao")
        @NotBlank @Size(max = 100) String fullName) {
}
