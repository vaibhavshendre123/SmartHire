package com.example.smarthire.controller;

import com.example.smarthire.dto.request.LoginRequest;
import com.example.smarthire.dto.request.RefreshRequest;
import com.example.smarthire.dto.request.RegisterRequest;
import com.example.smarthire.dto.response.AuthResponse;
import com.example.smarthire.entity.User;
import com.example.smarthire.enums.Role;
import com.example.smarthire.exception.ConflictException;
import com.example.smarthire.repository.UserRepository;
import com.example.smarthire.service.RefreshTokenService;
import com.example.smarthire.util.CurrentUser;
import com.example.smarthire.util.Emails;
import com.example.smarthire.util.JwtUtil;
import com.example.smarthire.util.PasswordPolicy;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final RefreshTokenService refreshTokenService;

    public AuthController(AuthenticationManager authenticationManager,
                          UserRepository userRepository,
                          PasswordEncoder passwordEncoder,
                          JwtUtil jwtUtil,
                          RefreshTokenService refreshTokenService) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.refreshTokenService = refreshTokenService;
    }

    /**
     * Creates a candidate or recruiter account.
     *
     * <h2>Privilege escalation fix</h2>
     * <p>{@code role} used to be taken straight from the request body and
     * persisted as-is, so anyone could POST {@code role: ADMIN} and obtain a
     * privileged account with a single unauthenticated request. Self-service
     * registration now accepts exactly two values; {@code ADMIN} has to be
     * provisioned by an administrator (or seeded), never chosen by the
     * caller.</p>
     *
     * <h2>Email normalisation</h2>
     * <p>The address is trimmed and lowercased <b>before</b> the existence
     * check, so {@code Ada@Example.com} and {@code ada@example.com} are the
     * same account rather than two.</p>
     *
     * <h2>Enumeration</h2>
     * <p>Duplicate addresses still return 409. Hiding it behind a 200 would be
     * the stronger privacy answer, but it degrades the sign-up UX and cannot
     * be done honestly until email verification exists (a real inbox proves
     * ownership without telling the caller). The endpoint is rate-limited
     * instead, which caps how fast addresses can be probed. Recorded as a
     * deliberate trade-off in {@code docs/API-CONTRACT.md}.</p>
     */
    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(@Valid @RequestBody RegisterRequest registerRequest) {
        Role role = registerRequest.getRole();
        if (role != Role.CANDIDATE && role != Role.RECRUITER) {
            throw new IllegalArgumentException(
                    "role must be CANDIDATE or RECRUITER. Administrative accounts are provisioned by an administrator.");
        }

        String weakReason = PasswordPolicy.rejectIfWeak(registerRequest.getPassword());
        if (weakReason != null) {
            throw new IllegalArgumentException(weakReason);
        }

        String email = Emails.normalize(registerRequest.getEmail());
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("An account with that email already exists. Sign in instead.");
        }

        User user = new User();
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(registerRequest.getPassword()));
        user.setRole(role);
        userRepository.save(user);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", "User registered successfully");
        body.put("email", email);
        body.put("role", role.name());
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    /**
     * Issues an access token and the refresh token that extends it.
     *
     * <p>The email is normalised the same way registration does, otherwise an
     * account created as {@code Ada@Example.com} could never sign in as
     * {@code ada@example.com}. Failures are reported as a single generic
     * message so the response cannot be used to discover which addresses are
     * registered.</p>
     *
     * <h2>Why two tokens now</h2>
     * <p>The access token is deliberately short-lived, so it cannot be
     * revoked; the refresh token is stored server-side and can. See
     * {@link RefreshTokenService}. Both are minted here, after the password
     * check has already passed — never before.</p>
     */
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest loginRequest) {
        String email = Emails.normalize(loginRequest.getEmail());

        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(email, loginRequest.getPassword()));

        // The provider has already loaded the account; reading its principal
        // avoids a second round-trip to the database.
        UserDetails userDetails = authentication.getPrincipal() instanceof UserDetails details
                ? details
                : null;
        if (userDetails == null) {
            // Unreachable with DaoAuthenticationProvider, but a missing
            // principal must not become a token minted for "null".
            throw new UsernameNotFoundException("Authenticated principal was not a UserDetails");
        }

        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new UsernameNotFoundException(
                        "Authenticated principal has no account row"));

        RefreshTokenService.IssuedTokens issued = refreshTokenService.issue(user);

        AuthResponse authResponse = new AuthResponse();
        authResponse.setToken(issued.token());
        authResponse.setRefreshToken(issued.refreshToken());
        authResponse.setExpiresInMs(issued.expiresInMs());
        authResponse.setEmail(userDetails.getUsername());
        authResponse.setRole(user.getRole() != null ? user.getRole().name() : null);
        return ResponseEntity.ok(authResponse);
    }

    /**
     * Exchanges a refresh token for a new access + refresh pair.
     *
     * <p>Rotation means each refresh token works once. The replacement is
     * issued only after the presented one has been consumed, so a stolen
     * token yields at most one pair, and presenting an already-used token
     * tears the whole session down rather than quietly issuing another.</p>
     *
     * <p>Not rate-limited alongside login: this is not a credential-guessing
     * surface. A refresh token is 256 bits of randomness, so an attacker
     * guessing is not a scenario, and the replay detection already handles
     * the case that matters.</p>
     */
    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshRequest refreshRequest) {
        RefreshTokenService.IssuedTokens issued =
                refreshTokenService.rotate(refreshRequest.getRefreshToken());

        String email = jwtUtil.extractEmail(issued.token());

        AuthResponse authResponse = new AuthResponse();
        authResponse.setToken(issued.token());
        authResponse.setRefreshToken(issued.refreshToken());
        authResponse.setExpiresInMs(issued.expiresInMs());
        authResponse.setEmail(email);
        authResponse.setRole(userRepository.findByEmail(email)
                .map(user -> user.getRole() != null ? user.getRole().name() : null)
                .orElse(null));
        return ResponseEntity.ok(authResponse);
    }

    /**
     * Ends the caller's session — every device, not just this one.
     *
     * <p>Signed in with a valid access token only; the refresh token is not
     * required, because a caller who can present an access token has already
     * proved who they are, and a logout that demanded the refresh token would
     * fail in exactly the case it is most needed: the client has already
     * discarded it.</p>
     *
     * <p>Deliberately returns 204 with no body. A logout that tells the
     * caller how many sessions it ended would confirm an account exists to an
     * attacker who has stolen a token — so the count is logged, never
     * returned.</p>
     */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        userRepository.findByEmail(CurrentUser.email()).ifPresent(refreshTokenService::revokeAllFor);
        return ResponseEntity.noContent().build();
    }

    /**
     * The caller as the server sees them — read from the token's principal,
     * never from the request.
     *
     * <p>Lets a client re-hydrate its session after a reload without trusting
     * whatever role happens to be sitting in localStorage. Note that a role
     * change on the server is therefore visible immediately, which is the
     * whole point: privileges are never taken from the client.</p>
     */
    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("email", CurrentUser.email());
        body.put("role", CurrentUser.primaryAuthority());
        return ResponseEntity.ok(body);
    }
}
