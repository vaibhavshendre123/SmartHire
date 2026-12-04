package com.example.smarthire.dto.request;

import jakarta.validation.constraints.NotBlank;

/**
 * Exchanges a refresh token for a new access + refresh pair.
 *
 * <p>Validation is {@code @NotBlank} rather than {@code @NotNull} on purpose:
 * an empty string is a present-but-unusable token, and letting it through
 * would reach the hashing code and fail there with a less useful message.</p>
 */
public class RefreshRequest {

    @NotBlank(message = "refreshToken is required")
    private String refreshToken;

    public String getRefreshToken() { return refreshToken; }
    public void setRefreshToken(String refreshToken) { this.refreshToken = refreshToken; }
}
