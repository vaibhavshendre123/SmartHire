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
     * @return the email (username) of the authenticated caller
     * @throws ForbiddenException when no authenticated principal is present
     */
    public static String email() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getPrincipal() == null) {
            throw new ForbiddenException("No authenticated user");
        }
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
