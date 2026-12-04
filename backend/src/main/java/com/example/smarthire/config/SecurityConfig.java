package com.example.smarthire.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * The security filter chain.
 *
 * <h2>Single source of truth for endpoint access</h2>
 *
 * <p><b>Endpoint-level authorization lives here and nowhere else.</b> The
 * per-endpoint rules below decide which HTTP method + path each role may
 * reach, and they run in the filter chain — before the DispatcherServlet — so
 * an unauthenticated caller is rejected with a JSON 401 without ever
 * instantiating a controller.</p>
 *
 * <p>Previously the same role requirements were duplicated as
 * {@code @PreAuthorize} annotations on the controllers. Two copies of a
 * permission rule inevitably drift, and an attacker only needs one of them to
 * be wrong. Those annotations have been removed; if you need to gate an
 * endpoint, add it here.</p>
 *
 * <p><b>Data-level authorization</b> (does this job/application belong to the
 * caller?) is a separate concern and lives in the service and controller
 * helpers, keyed off {@link com.example.smarthire.util.CurrentUser}. That
 * layer is fail-closed: a missing relationship denies rather than grants.</p>
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@EnableConfigurationProperties(CorsProperties.class)
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final SecurityProblemHandlers securityProblemHandlers;
    private final CorsProperties corsProperties;
    private final boolean apiDocsEnabled;

    public SecurityConfig(JwtAuthFilter jwtAuthFilter,
                          SecurityProblemHandlers securityProblemHandlers,
                          CorsProperties corsProperties,
                          @Value("${api-docs.enabled:true}") boolean apiDocsEnabled) {
        this.jwtAuthFilter = jwtAuthFilter;
        this.securityProblemHandlers = securityProblemHandlers;
        this.corsProperties = corsProperties;
        this.apiDocsEnabled = apiDocsEnabled;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            // Bearer tokens in the Authorization header are not sent
            // automatically by the browser, so CSRF does not apply to them.
            // The cookie-based endpoints added later opt in explicitly.
            .csrf(csrf -> csrf.disable())
            .cors(Customizer.withDefaults())
            .authorizeHttpRequests(authz -> {
                authz
                    .requestMatchers("/error").permitAll()
                    // Liveness probe — two booleans, no internals.
                    .requestMatchers("/health").permitAll()
                    // Only the three credential endpoints are public. This
                    // used to be "/api/v1/auth/**", which would have made
                    // every future auth endpoint public by default.
                    //
                    // /refresh is public by necessity, not by choice: its
                    // caller is, by definition, someone whose access token
                    // has already expired. It is not an unauthenticated
                    // surface in the way login is — the refresh token is 256
                    // bits of randomness and is single-use, so there is
                    // nothing to guess and a replay is detected.
                    .requestMatchers(HttpMethod.POST, "/api/v1/auth/register").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/v1/auth/refresh").permitAll();

                if (apiDocsEnabled) {
                    authz.requestMatchers("/swagger-ui.html", "/swagger-ui/**",
                            "/v3/api-docs", "/v3/api-docs/**").permitAll();
                }

                authz
                    // The administrative surface. ADMIN has never been
                    // registrable — the only one that exists was provisioned
                    // from the environment by AdminBootstrap — so this rule is
                    // as strong as the accounts capable of holding the role.
                    .requestMatchers("/api/v1/admin/**").hasAuthority("ADMIN")

                    // Job writes — recruiter/admin only
                    .requestMatchers(HttpMethod.POST, "/api/v1/jobs").hasAnyAuthority("RECRUITER", "ADMIN")
                    .requestMatchers(HttpMethod.PATCH, "/api/v1/jobs/*/status").hasAnyAuthority("RECRUITER", "ADMIN")

                    // Recruiter-scoped reads — never public, never candidate-accessible
                    .requestMatchers(HttpMethod.GET, "/api/v1/jobs/recruiter/*").hasAnyAuthority("RECRUITER", "ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/v1/applications/job/*").hasAnyAuthority("RECRUITER", "ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/v1/applications/recruiter").hasAnyAuthority("RECRUITER", "ADMIN")
                    .requestMatchers(HttpMethod.PATCH, "/api/v1/applications/*/status").hasAnyAuthority("RECRUITER", "ADMIN")

                    // Personalised job intelligence — a candidate's own
                    // profile is what gets scored, so these must never fall
                    // through to the public GET rule below.
                    .requestMatchers(HttpMethod.GET, "/api/v1/jobs/recommended").hasAuthority("CANDIDATE")
                    .requestMatchers(HttpMethod.GET, "/api/v1/jobs/*/match").hasAuthority("CANDIDATE")

                    // Dashboards — aggregated reads scoped to the caller
                    .requestMatchers("/api/v1/dashboard/candidate").hasAuthority("CANDIDATE")
                    .requestMatchers("/api/v1/dashboard/**").hasAnyAuthority("RECRUITER", "ADMIN")

                    // Company setup. Recruiters only — a candidate minting a
                    // company would be able to attach job postings to it, and
                    // company ownership is what the verification gate reads.
                    .requestMatchers("/api/v1/company", "/api/v1/company/**")
                        .hasAnyAuthority("RECRUITER", "ADMIN")

                    // Onboarding. Status is readable by any signed-in role —
                    // the login redirect has to ask even to learn that there
                    // is nothing to ask about — but every WRITE is
                    // candidate-only, for the same reason as resume upload:
                    // each of these creates a candidate profile on first use,
                    // and a recruiter minting one would inject a fake
                    // applicant into the matching pool.
                    .requestMatchers(HttpMethod.PUT, "/api/v1/onboarding/education")
                        .hasAuthority("CANDIDATE")
                    .requestMatchers(HttpMethod.PUT, "/api/v1/onboarding/experience")
                        .hasAuthority("CANDIDATE")
                    .requestMatchers(HttpMethod.POST, "/api/v1/onboarding/complete",
                            "/api/v1/onboarding/skip")
                        .hasAuthority("CANDIDATE")

                    // Resume upload/download is candidate-only. The service
                    // creates a candidate profile when none exists, so leaving
                    // this to the generic authenticated() rule below would
                    // let a recruiter mint themselves a candidate profile —
                    // and a candidate profile is exactly what the matching
                    // engine scores, so that is a way to inject fake
                    // applicants into recommendations.
                    .requestMatchers(HttpMethod.POST, "/api/v1/profile/candidate/resume")
                        .hasAuthority("CANDIDATE")
                    .requestMatchers(HttpMethod.GET, "/api/v1/profile/candidate/resume")
                        .hasAuthority("CANDIDATE")
                    .requestMatchers(HttpMethod.DELETE, "/api/v1/profile/candidate/resume")
                        .hasAuthority("CANDIDATE")

                    // Own-profile reads/writes require authentication
                    .requestMatchers("/api/v1/profile/**").authenticated()
                    .requestMatchers(HttpMethod.GET, "/api/v1/auth/me").authenticated()
                    // Logout needs a valid access token: it revokes the
                    // whole session, so it must not be reachable
                    // anonymously, and it is not matched by the public
                    // rules above.
                    .requestMatchers(HttpMethod.POST, "/api/v1/auth/logout").authenticated()

                    // Own applications, including the /my/check and /my/...
                    // sub-routes. The `/**` form is needed alongside the exact
                    // path because Spring Security 6 matches PathPatterns,
                    // and `/my/**` does not also match `/my`.
                    .requestMatchers("/api/v1/applications/my", "/api/v1/applications/my/**").authenticated()
                    .requestMatchers(HttpMethod.POST, "/api/v1/applications/apply/*").hasAuthority("CANDIDATE")

                    // Public job browsing. The service layer enforces
                    // PUBLISHED-only visibility for anonymous/candidate callers;
                    // owners and admins may still read their own drafts.
                    .requestMatchers(HttpMethod.GET, "/api/v1/jobs/**").permitAll()

                    .anyRequest().authenticated();
            })
            .sessionManagement(sess -> sess.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            // Same JSON body as @RestControllerAdvice, instead of an empty
            // 401 or the container's default HTML error page.
            .exceptionHandling(handler -> handler
                    .authenticationEntryPoint(securityProblemHandlers)
                    .accessDeniedHandler(securityProblemHandlers))
            .headers(headers -> headers
                    .httpStrictTransportSecurity(hsts -> hsts
                            .maxAgeInSeconds(31536000)
                            .includeSubDomains(true))
                    .contentTypeOptions(options -> { })
                    .frameOptions(frame -> frame.deny())
                    .referrerPolicy(referrer -> referrer
                            .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /**
     * Exact-origin allow-list bound from typed {@link CorsProperties}.
     *
     * <p>Credentials stay enabled but the origin list can never be
     * {@code *}: credentialed CORS forbids a wildcard, and an open allow-list
     * would let any site issue state-changing requests as a logged-in user.</p>
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(corsProperties.getAllowedOrigins());
        configuration.setAllowedMethods(corsProperties.getAllowedMethods());
        configuration.setAllowedHeaders(corsProperties.getAllowedHeaders());
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(corsProperties.getMaxAge());

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
