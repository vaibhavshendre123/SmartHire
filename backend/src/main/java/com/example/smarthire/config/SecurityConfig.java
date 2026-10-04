package com.example.smarthire.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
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
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;

    public SecurityConfig(JwtAuthFilter jwtAuthFilter) {
        this.jwtAuthFilter = jwtAuthFilter;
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
            .csrf(csrf -> csrf.disable())
            .cors(Customizer.withDefaults())
            .authorizeHttpRequests(authz -> authz
                .requestMatchers("/error").permitAll()
                .requestMatchers("/api/v1/auth/**").permitAll()
                .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()

                // Job writes — recruiter/admin only
                .requestMatchers(HttpMethod.POST, "/api/v1/jobs").hasAnyAuthority("RECRUITER", "ADMIN")
                .requestMatchers(HttpMethod.PATCH, "/api/v1/jobs/*/status").hasAnyAuthority("RECRUITER", "ADMIN")

                // Recruiter-scoped reads — never public, never candidate-accessible
                .requestMatchers(HttpMethod.GET, "/api/v1/jobs/recruiter/*").hasAnyAuthority("RECRUITER", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/v1/applications/job/*").hasAnyAuthority("RECRUITER", "ADMIN")
                .requestMatchers(HttpMethod.PATCH, "/api/v1/applications/*/status").hasAnyAuthority("RECRUITER", "ADMIN")

                // Own-profile reads/writes require authentication
                .requestMatchers("/api/v1/profile/**").authenticated()

                // Own applications
                .requestMatchers("/api/v1/applications/my").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/v1/applications/apply/*").hasAuthority("CANDIDATE")

                // Public job browsing (service layer exposes PUBLISHED only)
                .requestMatchers(HttpMethod.GET, "/api/v1/jobs/**").permitAll()

                .anyRequest().authenticated()
            )
            .sessionManagement(sess -> sess.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(handler -> handler.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        // Restrict to configured origins instead of wildcard "*".
        // A wildcard cannot be used with credentials, and it allows any site
        // to call the API on behalf of a logged-in user.
        String origins = System.getenv().getOrDefault("CORS_ALLOWED_ORIGINS",
                "http://localhost:5173,http://localhost:3000");
        configuration.setAllowedOrigins(List.of(origins.split("\\s*,\\s*")));

        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
