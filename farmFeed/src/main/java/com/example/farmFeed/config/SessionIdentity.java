package com.example.farmFeed.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class SessionIdentity {

    private static final String ROLE_ATTRIBUTE = "farmfeed_role";
    private static final String USER_ID_ATTRIBUTE = "farmfeed_user_id";

    public void establish(HttpServletRequest request, String role, Long userId) {
        HttpSession existingSession = request.getSession(false);
        if (existingSession != null) {
            existingSession.invalidate();
        }

        HttpSession session = request.getSession(true);
        session.setAttribute(ROLE_ATTRIBUTE, role);
        session.setAttribute(USER_ID_ATTRIBUTE, userId);
        session.setMaxInactiveInterval(30 * 60);
    }

    public long authenticatedUserId(HttpServletRequest request, String role) {
        HttpSession session = request.getSession(false);
        requireRole(session, role);
        return ((Number) session.getAttribute(USER_ID_ATTRIBUTE)).longValue();
    }

    public void requireRole(HttpServletRequest request, String role) {
        requireRole(request.getSession(false), role);
    }

    public void requireAnyRole(HttpServletRequest request, String... roles) {
        HttpSession session = request.getSession(false);
        for (String role : roles) {
            if (session != null && role.equals(session.getAttribute(ROLE_ATTRIBUTE))
                    && session.getAttribute(USER_ID_ATTRIBUTE) instanceof Number) {
                return;
            }
        }
        throw new AuthorizationException(HttpStatus.UNAUTHORIZED, "Authentication is required");
    }

    public void requireUser(HttpServletRequest request, String role, Long userId) {
        HttpSession session = request.getSession(false);
        requireRole(session, role);
        if (userId == null || !userId.equals(((Number) session.getAttribute(USER_ID_ATTRIBUTE)).longValue())) {
            throw new AuthorizationException(HttpStatus.FORBIDDEN, "You cannot access another user's data");
        }
    }

    public boolean hasRole(HttpServletRequest request, String role) {
        HttpSession session = request.getSession(false);
        return session != null && role.equals(session.getAttribute(ROLE_ATTRIBUTE))
                && session.getAttribute(USER_ID_ATTRIBUTE) instanceof Number;
    }

    private void requireRole(HttpSession session, String role) {
        if (session == null
                || !role.equals(session.getAttribute(ROLE_ATTRIBUTE))
                || !(session.getAttribute(USER_ID_ATTRIBUTE) instanceof Number)) {
            throw new AuthorizationException(HttpStatus.UNAUTHORIZED, "Authentication is required");
        }
    }

    public static class AuthorizationException extends RuntimeException {
        private final HttpStatus status;

        public AuthorizationException(HttpStatus status, String message) {
            super(message);
            this.status = status;
        }

        public HttpStatus getStatus() {
            return status;
        }
    }
}
