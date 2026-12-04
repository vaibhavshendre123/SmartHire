package com.example.smarthire.dto.response;

/**
 * The two halves of a session.
 *
 * <p>{@code token} is the short-lived access token the client puts in the
 * {@code Authorization} header; {@code refreshToken} is the long-lived
 * credential it exchanges for a fresh pair. Only {@code token} is ever sent
 * to the API again — the refresh token exists at the server solely as a
 * hash, so it cannot be recovered from a database dump.</p>
 *
 * <p>{@code expiresInMs} is included so a client can refresh <i>before</i>
 * the access token expires rather than discovering it has expired through a
 * 401. Clients that ignore it still work; they just refresh reactively.</p>
 *
 * <p>{@code role} is filled in by the controller, never by the token: roles
 * are read from the database on every request, so disabling an account takes
 * effect immediately rather than at token expiry.</p>
 */
public class AuthResponse {
    private String token;
    private String refreshToken;
    private long expiresInMs;
    private String email;
    private String role;

    public AuthResponse() {}

    public AuthResponse(String token, String email) {
        this.token = token;
        this.email = email;
        this.role = null;
    }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }

    public String getRefreshToken() { return refreshToken; }
    public void setRefreshToken(String refreshToken) { this.refreshToken = refreshToken; }

    public long getExpiresInMs() { return expiresInMs; }
    public void setExpiresInMs(long expiresInMs) { this.expiresInMs = expiresInMs; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
}
