package com.example.smarthire.util;

import com.example.smarthire.exception.ForbiddenException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Small helper for reading the identity of the caller from the JWT-backed
 * SecurityContext.
 *
 * Centralising this here is what allows controllers to stop trusting
 * client-supplied query parameters such as {@code candidateEmail} or
 * {@code recruiterId} — the single most important authorization fix in the
 * project.
 */
public final class CurrentUser {

    private CurrentUser() {
    }

    /**
     * @return true when no real principal is attached (anonymous visitor, or
     *         Spring Security's {@code anonymousUser} placeholder)
     *
     * <p>Callers use this to answer "should this resource look absent?" rather
     * than letting {@link #email()} throw a 403 — a 403 on an unpublished
     * resource confirms that it exists.</p>
     */
    public static boolean isAnonymous() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getPrincipal() == null || !auth.isAuthenticated()) {
            return true;
        }
        Object principal = auth.getPrincipal();
        // AnonymousAuthenticationFilter installs the literal "anonymousUser".
        return principal instanceof String username && "anonymousUser".equals(username);
    }

    /**
     * @return the email of the authenticated caller, or {@code null} when the
     *         caller is anonymous
     */
    public static String emailOrNull() {
        if (isAnonymous()) {
            return null;
        }
        return email();
    }

    /**
     * @return the email (username) of the authenticated caller
     * @throws ForbiddenException when no authenticated principal is present
     */
    public static String email() {
        if (isAnonymous()) {
            throw new ForbiddenException("No authenticated user");
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Object principal = auth.getPrincipal();
        if (principal instanceof UserDetails userDetails) {
            return userDetails.getUsername();
        }
        return principal.toString();
    }

    /** @return true when the caller carries one of the given authorities. */
    public static boolean hasAnyRole(String... roles) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return false;
        }
        for (GrantedAuthority authority : auth.getAuthorities()) {
            for (String role : roles) {
                if (role.equals(authority.getAuthority())) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * @return the caller's granted authority (roles are mutually exclusive in
     *         this system), or {@code null} when nobody is authenticated
     */
    public static String primaryAuthority() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return null;
        }
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .findFirst()
                .orElse(null);
    }

    /**
     * Asserts that the caller owns the given owner-email, or is an ADMIN.
     *
     * @throws ForbiddenException when a non-admin caller tries to act on
     *                            another user's data
     */
    public static void assertOwnerOrAdmin(String ownerEmail) {
        String caller = email();
        if (hasAnyRole("ADMIN")) {
            return;
        }
        if (!caller.equalsIgnoreCase(ownerEmail)) {
            throw new ForbiddenException("You are not allowed to access this resource");
        }
    }
}
