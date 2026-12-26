package com.campusactivity.planner.account;

import com.campusactivity.planner.api.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

@Component
public class AccountSession {
    private static final String STATE_ATTRIBUTE = AccountSession.class.getName() + ".state";
    private static final String CSRF_HEADER = "X-CSRF-TOKEN";
    private static final SessionState ANONYMOUS = new SessionState(null, null);

    private final SecureRandom random = new SecureRandom();

    public Long verify(HttpServletRequest request, boolean authenticated, boolean csrfProtected) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return verify(request, ANONYMOUS, authenticated, csrfProtected);
        }
        synchronized (session) {
            return verify(request, currentState(session), authenticated, csrfProtected);
        }
    }

    String csrfToken(HttpServletRequest request) {
        try {
            return getOrCreateToken(request.getSession(true));
        } catch (IllegalStateException invalidatedSession) {
            // A login or logout in another request may have invalidated the session.
            return getOrCreateToken(request.getSession(true));
        }
    }

    private String getOrCreateToken(HttpSession session) {
        synchronized (session) {
            SessionState current = getState(session);
            if (current.token() != null) {
                return current.token();
            }
            byte[] bytes = new byte[32];
            random.nextBytes(bytes);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            session.setAttribute(STATE_ATTRIBUTE, new SessionState(current.userId(), token));
            return token;
        }
    }

    void login(HttpServletRequest request, long userId) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            throw csrfFailed();
        }
        synchronized (session) {
            // A concurrent login or logout can invalidate the token during credential verification.
            verify(request, currentState(session), false, true);
            session.invalidate();
            request.getSession(true).setAttribute(STATE_ATTRIBUTE, new SessionState(userId, null));
        }
    }

    void logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            throw authenticationRequired();
        }
        synchronized (session) {
            verify(request, currentState(session), true, true);
            session.invalidate();
        }
    }

    private static SessionState currentState(HttpSession session) {
        try {
            return getState(session);
        } catch (IllegalStateException expiredSession) {
            return ANONYMOUS;
        }
    }

    private static SessionState getState(HttpSession session) {
        SessionState state = (SessionState) session.getAttribute(STATE_ATTRIBUTE);
        return state == null ? ANONYMOUS : state;
    }

    private static Long verify(HttpServletRequest request, SessionState state,
                               boolean authenticated, boolean csrfProtected) {
        if (authenticated && state.userId() == null) {
            throw authenticationRequired();
        }
        if (csrfProtected && !matchesCsrfToken(request, state.token())) {
            throw csrfFailed();
        }
        return state.userId();
    }

    private static boolean matchesCsrfToken(HttpServletRequest request, String expected) {
        var headers = request.getHeaders(CSRF_HEADER);
        if (expected == null || !headers.hasMoreElements()) {
            return false;
        }
        String provided = headers.nextElement();
        return !headers.hasMoreElements() && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), provided.getBytes(StandardCharsets.UTF_8));
    }

    static ApiException authenticationRequired() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED", "请先登录。");
    }

    private static ApiException csrfFailed() {
        return new ApiException(HttpStatus.FORBIDDEN, "CSRF_FAILED", "请求令牌无效，请获取新令牌后重试。");
    }

    private record SessionState(Long userId, String token) {
    }
}
