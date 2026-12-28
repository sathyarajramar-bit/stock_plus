package com.stockpulse.auth.dto;

import jakarta.validation.constraints.Size;

public record RefreshTokenRequest(@Size(max = 200) String refreshToken) {
}
