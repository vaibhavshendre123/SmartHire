package com.example.smarthire.config;

import com.example.smarthire.controller.AuthController;
import com.example.smarthire.repository.UserRepository;
import com.example.smarthire.service.RefreshTokenService;
import com.example.smarthire.service.UserDetailsServiceImpl;
import com.example.smarthire.util.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Rate limiting, end to end through the real filter chain.
 *
 * <p>The limit is deliberately set to 3 for this class so the boundary is
 * reachable; a separate property set also means a separate cached context,
 * so these counters never leak into (or are leaked from) the auth validation
 * tests.</p>
 *
 * <p>No database: every collaborator is a mock.</p>
 */
@WebMvcTest(controllers = AuthController.class)
@Import({
        SecurityConfig.class,
        JwtAuthFilter.class,
        SecurityProblemHandlers.class
})
@TestPropertySource(properties = {
        "cors.allowed-origins=http://localhost:5173",
        "api-docs.enabled=false",
        "rate-limit.auth-per-minute=3"
})
class RateLimitWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuthenticationManager authenticationManager;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private PasswordEncoder passwordEncoder;

    @MockBean
    private JwtUtil jwtUtil;

    @MockBean
    private UserDetailsServiceImpl userDetailsService;

    /**
     * Login mints an access + refresh pair through this service, so the
     * controller cannot be constructed without it. Mocked because these tests
     * assert throttling, not token issuance.
     */
    @MockBean
    private RefreshTokenService refreshTokenService;

    @Autowired
    private RateLimitFilter rateLimitFilter;

    @BeforeEach
    void resetCounters() {
        // One shared filter instance per cached context; without this, the
        // windows filled by one test would throttle the next.
        rateLimitFilter.limiter().reset();
    }

    /* ------------------------------- limits -------------------------------- */

    @Test
    @DisplayName("the fourth credential submission in a minute is a 429 with a machine-readable code")
    void fourthAuthAttemptIsRejected() throws Exception {
        for (int i = 0; i < 3; i++) {
            register().andExpect(status().isBadRequest());
        }

        register()
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    @DisplayName("a 429 body is the same problem+json shape as every other error")
    void rateLimitedBodyUsesTheStandardErrorEnvelope() throws Exception {
        exhaust();

        register()
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Content-Type", "application/problem+json"))
                .andExpect(jsonPath("$.title").value("Too Many Requests"));
    }

    @Test
    @DisplayName("only the credential bucket is throttled — other endpoints keep answering")
    void otherEndpointsAreNotThrottled() throws Exception {
        exhaust();

        // Same client, but not a login/register/apply/search request: it must
        // reach security normally (401), not the limiter (429).
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("a different client address has its own bucket")
    void bucketsArePerClient() throws Exception {
        exhaust();

        mockMvc.perform(fromAnotherClient())
                .andExpect(status().isBadRequest());
    }

    /* ------------------------------- helpers ------------------------------- */

    private void exhaust() throws Exception {
        for (int i = 0; i < 3; i++) {
            register().andExpect(status().isBadRequest());
        }
    }

    private org.springframework.test.web.servlet.ResultActions register() throws Exception {
        return mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"someone@test.com\",\"password\":\"x\",\"role\":\"CANDIDATE\"}"));
    }

    /** The same request as above, but from a different source address. */
    private MockHttpServletRequestBuilder fromAnotherClient() {
        return post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .with(request -> {
                    request.setRemoteAddr("10.9.8.7");
                    return request;
                })
                .content("{\"email\":\"someone@test.com\",\"password\":\"x\",\"role\":\"CANDIDATE\"}");
    }
}
