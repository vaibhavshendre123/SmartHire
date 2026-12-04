package com.example.smarthire.controller;

import com.example.smarthire.config.JwtAuthFilter;
import com.example.smarthire.config.SecurityConfig;
import com.example.smarthire.config.SecurityProblemHandlers;
import com.example.smarthire.repository.UserRepository;
import com.example.smarthire.service.RefreshTokenService;
import com.example.smarthire.service.UserDetailsServiceImpl;
import com.example.smarthire.util.JwtUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web-layer security tests for {@code /api/v1/auth}.
 *
 * <p>Runs against the real {@link SecurityConfig} filter chain and the real
 * {@link SecurityProblemHandlers}, so a green run means the rules hold in the
 * assembled application — not just in isolation.</p>
 *
 * <p>No database: every collaborator is a mock, so these tests need no MySQL
 * and will run in CI.</p>
 */
@WebMvcTest(controllers = AuthController.class)
@Import({
        SecurityConfig.class,
        JwtAuthFilter.class,
        SecurityProblemHandlers.class
        // CorsProperties is deliberately NOT imported: SecurityConfig already
        // registers it via @EnableConfigurationProperties, and importing it
        // again produces a duplicate bean.
})
@TestPropertySource(properties = {
        "cors.allowed-origins=http://localhost:5173",
        "api-docs.enabled=false",
        // This class fires many register/login requests from one address to
        // assert on validation; throttling has its own dedicated test.
        "rate-limit.enabled=false"
})
class AuthControllerWebTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
     * Login now mints an access + refresh pair through this service, so the
     * controller cannot be constructed without it. Mocked like every other
     * collaborator here: this class asserts on the security chain, not on
     * token issuance, and issuing a token would need the database.
     */
    @MockBean
    private RefreshTokenService refreshTokenService;

    /* --------------------------- role escalation -------------------------- */

    @Test
    @DisplayName("self-registration as ADMIN returns 400 and never touches the database")
    void adminSelfRegistrationIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("mallory@test.com", "Correct-Horse-9", "ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("CANDIDATE or RECRUITER")));

        verify(userRepository, never()).save(any());
        verify(userRepository, never()).existsByEmail(anyString());
    }

    @Test
    @DisplayName("ADMIN role is rejected even when the rest of the payload is valid")
    void adminRoleRejectedRegardlessOfOtherFields() throws Exception {
        // The role deserialises fine (it is a real enum value), so the 400
        // comes from the authorization rule rather than from Jackson failing
        // to bind the body.
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("admin@test.com", "Correct-Horse-9", "ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("candidate and recruiter self-registration are accepted")
    void candidateAndRecruiterRegistrationAccepted() throws Exception {
        when(userRepository.existsByEmail(anyString())).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("{bcrypt}$2a$10$hash");

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("cand@test.com", "Correct-Horse-9", "CANDIDATE")))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("recr@test.com", "Correct-Horse-9", "RECRUITER")))
                .andExpect(status().isCreated());
    }

    /* ----------------------------- passwords ------------------------------ */

    @Test
    @DisplayName("passwords shorter than 10 characters are rejected")
    void shortPasswordRejected() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("weak@test.com", "123456789", "CANDIDATE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("10 and 72 characters")));

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("a common password of sufficient length is still rejected")
    void commonPasswordRejected() throws Exception {
        // 11 characters, so it clears the length rule and must be caught by
        // the common-password check instead.
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("common@test.com", "password123", "CANDIDATE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("too common")));

        verify(userRepository, never()).save(any());
    }

    /* --------------------------- normalisation ---------------------------- */

    @Test
    @DisplayName("the email is lowercased before the existence check, so two spellings are one account")
    void emailNormalisedBeforeExistenceCheck() throws Exception {
        when(userRepository.existsByEmail(anyString())).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("{bcrypt}$2a$10$hash");

        // Surrounding whitespace is a validation error (400, rejected before
        // the controller runs); casing is the attack surface that matters —
        // "Ada@Example.COM" must not become a second account.
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("Ada@Example.COM", "Correct-Horse-9", "CANDIDATE")))
                .andExpect(status().isCreated());

        verify(userRepository).existsByEmail("ada@example.com");
        verify(userRepository).save(any());
    }

    @Test
    @DisplayName("a differently-cased duplicate is still a duplicate")
    void differentlyCasedDuplicateIsConflict() throws Exception {
        when(userRepository.existsByEmail("ada@example.com")).thenReturn(true);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("ADA@EXAMPLE.COM", "Correct-Horse-9", "CANDIDATE")))
                .andExpect(status().isConflict());

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("surrounding whitespace is rejected as invalid rather than silently stored")
    void surroundingWhitespaceRejected() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("  ada@example.com  ", "Correct-Horse-9", "CANDIDATE")))
                .andExpect(status().isBadRequest());

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("a duplicate address gets 409 with the standard error envelope")
    void duplicateEmailConflict() throws Exception {
        when(userRepository.existsByEmail("ada@example.com")).thenReturn(true);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("ada@example.com", "Correct-Horse-9", "CANDIDATE")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.status").value(409));

        verify(userRepository, never()).save(any());
    }

    /* -------------------------- error envelope ---------------------------- */

    @Test
    @DisplayName("errors are RFC 7807 problem+json and still carry the message extension")
    void errorEnvelopeIsProblemJson() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("bad-role@test.com", "Correct-Horse-9", "ADMIN")))
                .andExpect(status().isBadRequest())
                .andReturn();

        String contentType = result.getResponse().getContentType();
        assertThat(contentType).contains("application/problem+json");

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.get("title").asText()).isEqualTo("Bad Request");
        assertThat(body.get("detail").asText()).isNotBlank();
        // The SPA reads data.message — it must survive the ProblemDetail move.
        assertThat(body.get("message").asText()).isEqualTo(body.get("detail").asText());
        assertThat(body.get("timestamp").asText()).isNotBlank();
    }

    @Test
    @DisplayName("a rejection from the security chain carries the same code extension as any other error")
    void securityErrorsCarryTheMachineReadableCode() throws Exception {
        // 401/403 are written by the entry point, outside the advice, so they
        // used to be the one error shape without `code` — clients branching on
        // it would silently fall through on every session expiry.
        MvcResult result = mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .get("/api/v1/anything"))
                .andExpect(status().isUnauthorized())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.get("code").asText()).isEqualTo("UNAUTHORIZED");
        assertThat(body.get("success").asBoolean()).isFalse();
        assertThat(body.get("message").asText()).isEqualTo(body.get("detail").asText());
        assertThat(body.get("timestamp").asText()).isNotBlank();
    }

    /* -------------------------- security headers -------------------------- */

    @Test
    @DisplayName("all four security headers are emitted, HSTS on secure requests")
    void securityHeadersEmitted() throws Exception {
        // springdoc is disabled for this slice, so the path falls through to
        // anyRequest().authenticated() -> 401. HeaderWriterFilter runs before
        // the status is committed, so the headers are still present.
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/anything").secure(true))
                .andExpect(status().isUnauthorized())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("X-Content-Type-Options", "nosniff"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("X-Frame-Options", "DENY"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Referrer-Policy", "no-referrer"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Strict-Transport-Security",
                                org.hamcrest.Matchers.containsString("max-age=31536000")));
    }

    @Test
    @DisplayName("HSTS is deliberately withheld over plain HTTP, as the spec requires")
    void hstsNotSentOverPlainHttp() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/anything"))
                .andExpect(status().isUnauthorized())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .doesNotExist("Strict-Transport-Security"));
    }

    /* ------------------------------ helpers -------------------------------- */

    private String registerBody(String email, String password, String role) throws Exception {
        return objectMapper.writeValueAsString(
                java.util.Map.of("email", email, "password", password, "role", role));
    }
}
