package com.example.smarthire.config;

import com.example.smarthire.exception.ProblemDetails;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Emits the standard RFC 7807 body for rejections raised by the security
 * filter chain.
 *
 * <p>These run <i>outside</i> the DispatcherServlet, so
 * {@code @RestControllerAdvice} never sees them: without this class an
 * unauthenticated request got a bare {@code 401} with an empty body (from
 * {@code HttpStatusEntryPoint}) and a wrong-role request got the default
 * container error page — both a different shape from every other error the
 * API returns, forcing clients to special-case them.</p>
 *
 * <p>Both responses deliberately say nothing about <i>why</i> access was
 * denied beyond the status, so they cannot be used to probe which accounts or
 * endpoints exist.</p>
 */
@Component
public class SecurityProblemHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final ObjectMapper objectMapper;

    public SecurityProblemHandlers(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        String message = request.getHeader("Authorization") != null
                ? "Your session is invalid or has expired. Please sign in again."
                : "Authentication is required to access this resource.";
        write(response, request, HttpStatus.UNAUTHORIZED, message);
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        write(response, request, HttpStatus.FORBIDDEN,
                "You do not have permission to perform this action");
    }

    private void write(HttpServletResponse response, HttpServletRequest request,
                       HttpStatus status, String message) throws IOException {
        if (response.isCommitted()) {
            return;
        }

        // Reuse the shared builder so field order and extensions are identical
        // to the @RestControllerAdvice responses.
        ResponseEntity<ProblemDetail> entity = ProblemDetails.of(status, message, request.getRequestURI());
        ProblemDetail body = entity.getBody();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", String.valueOf(body.getType()));
        payload.put("title", body.getTitle());
        payload.put("status", body.getStatus());
        payload.put("detail", body.getDetail());
        payload.put("instance", body.getInstance());
        payload.put("error", body.getProperties().get("error"));
        payload.put("message", body.getProperties().get("message"));
        payload.put("timestamp", body.getProperties().get("timestamp"));

        response.setStatus(status.value());
        response.setContentType(entity.getHeaders().getContentType().toString());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), payload);
    }
}
