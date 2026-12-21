package com.carddemo.auth;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class SessionStore {

    private final Map<String, SessionContext> sessions = new ConcurrentHashMap<>();

    public SessionContext create(String userId, String userType, String targetProgram, String targetTranId) {
        String token = UUID.randomUUID().toString();
        SessionContext ctx = new SessionContext(token, userId, userType, targetProgram, targetTranId);
        sessions.put(token, ctx);
        return ctx;
    }

    public Optional<SessionContext> find(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(sessions.get(token));
    }

    public void remove(String token) {
        if (token != null) {
            sessions.remove(token);
        }
    }
}
