package com.example.smarthire.exception;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.ExceptionHandlerMethodResolver;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Status-code mapping for the exception advice.
 *
 * <p>The interesting case is not that a handler returns 403 — it is that
 * Spring actually <em>picks</em> it. {@code AccessDeniedException} roots at
 * {@link RuntimeException}, and before this phase the advice had only a
 * {@code RuntimeException} catch-all, so every authorization denial was
 * reported as a <b>500</b>. {@link ExceptionHandlerMethodResolver} is the exact
 * class Spring MVC uses to choose a handler, so asserting on it proves the
 * resolution rather than just the handler body.</p>
 */
class GlobalExceptionHandlerTest {

    private final ExceptionHandlerMethodResolver resolver =
            new ExceptionHandlerMethodResolver(GlobalExceptionHandler.class);

    private final GlobalExceptionHandler advice = new GlobalExceptionHandler();

    /* --------------------------- handler resolution ----------------------- */

    @Test
    @DisplayName("AccessDeniedException resolves to the 403 handler, not the RuntimeException catch-all")
    void accessDeniedResolvesToForbiddenHandler() {
        Method resolved = resolver.resolveMethod(new AccessDeniedException("nope"));

        assertThat(resolved).as("a handler must be found at all").isNotNull();
        assertThat(resolved.getName()).isEqualTo("handleAccessDenied");
        assertThat(resolved.getAnnotation(ExceptionHandler.class).value())
                .containsExactly(AccessDeniedException.class);
    }

    @Test
    @DisplayName("a credential failure resolves to the 401 handler, not the catch-all")
    void authenticationResolvesToUnauthorizedHandler() {
        // BadCredentialsException is one level below AuthenticationException,
        // so this also proves the handler is inherited correctly.
        Method resolved = resolver.resolveMethod(new BadCredentialsException("Bad credentials"));

        assertThat(resolved).isNotNull();
        assertThat(resolved.getName()).isEqualTo("handleAuthentication");
        assertThat(resolved.getAnnotation(ExceptionHandler.class).value())
                .containsExactly(org.springframework.security.core.AuthenticationException.class);
    }

    @Test
    @DisplayName("an ordinary RuntimeException still falls through to the catch-all")
    void plainRuntimeExceptionResolvesToCatchAll() {
        Method resolved = resolver.resolveMethod(new RuntimeException("boom"));

        assertThat(resolved).isNotNull();
        assertThat(resolved.getName()).isEqualTo("handleRuntime");
    }

    @Test
    @DisplayName("the subtypes above share a supertype, so the specificity contest is real")
    void specificityContestIsReal() {
        // If these two ever resolved to the same method, the other assertions
        // would be vacuous. Sanity-check that they are distinct handlers.
        Method accessDenied = resolver.resolveMethod(new AccessDeniedException("x"));
        Method plain = resolver.resolveMethod(new RuntimeException());

        assertThat(accessDenied).isNotNull();
        assertThat(plain).isNotNull();
        assertThat(accessDenied.getName()).isNotEqualTo(plain.getName());
    }

    /* ------------------------------ statuses ------------------------------- */

    @Test
    @DisplayName("an access denial is 403 with a non-leaky message")
    void accessDeniedIs403() {
        ResponseEntity<ProblemDetail> response =
                advice.handleAccessDenied(new AccessDeniedException("Job 7 recruiter_id=null"));

        assertThat(response.getStatusCode().value()).isEqualTo(HttpStatus.FORBIDDEN.value());
        assertThat(response.getBody().getDetail())
                .isEqualTo("You do not have permission to perform this action");
        // the raw message must not be echoed — it could describe the resource
        assertThat(response.getBody().getDetail()).doesNotContain("Job 7");
    }

    @Test
    @DisplayName("a failed login is 401 and never says which half of the pair was wrong")
    void authenticationIsGeneric401() {
        ResponseEntity<ProblemDetail> response = advice.handleAuthentication(
                new BadCredentialsException("User not found with email: ada@x.test"));

        assertThat(response.getStatusCode().value()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
        assertThat(response.getBody().getDetail()).isEqualTo("Invalid email or password");
        assertThat(response.getBody().getDetail()).doesNotContain("ada@x.test");
    }

    @Test
    @DisplayName("an unhandled exception is a generic 500 — no stack or SQL text")
    void unhandledIsGeneric500() {
        ResponseEntity<ProblemDetail> response =
                advice.handleRuntime(new RuntimeException("could not execute statement [insert into users]"));

        assertThat(response.getStatusCode().value()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
        assertThat(response.getBody().getDetail())
                .isEqualTo("Something went wrong on the server. Please try again shortly.");
        assertThat(response.getBody().getDetail()).doesNotContain("insert into");
    }

    @Test
    @DisplayName("a constraint violation reports a generic conflict, not the constraint name")
    void constraintViolationIs409() {
        ResponseEntity<ProblemDetail> response = advice.handleDataIntegrity(
                new DataIntegrityViolationException(
                        "could not execute statement; constraint [uk_users_email]"));

        assertThat(response.getStatusCode().value()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat(response.getBody().getDetail())
                .isEqualTo("The record already exists or conflicts with existing data");
        assertThat(response.getBody().getDetail()).doesNotContain("uk_users_email");
    }

    /* ------------------------------ envelope ------------------------------- */

    @Test
    @DisplayName("every response is problem+json and keeps the message extension the SPA reads")
    void envelopeShape() {
        ResponseEntity<ProblemDetail> response =
                advice.handleNotFound(new NotFoundException("Job not found with id: 999999"));

        assertThat(response.getStatusCode().value()).isEqualTo(HttpStatus.NOT_FOUND.value());
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);

        ProblemDetail body = response.getBody();
        assertThat(body.getStatus()).isEqualTo(404);
        assertThat(body.getTitle()).isEqualTo("Not Found");
        assertThat(body.getType().toString()).isEqualTo("about:blank");
        assertThat(body.getDetail()).isEqualTo("Job not found with id: 999999");
        assertThat(body.getProperties().get("message")).isEqualTo(body.getDetail());
        assertThat(body.getProperties().get("error")).isEqualTo("Not Found");
        assertThat(body.getProperties().get("timestamp")).isNotNull();
    }
}
