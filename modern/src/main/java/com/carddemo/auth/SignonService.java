package com.carddemo.auth;

import com.carddemo.domain.UserSecurity;
import com.carddemo.repository.UserSecurityRepository;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Java equivalent of {@code app/cbl/COSGN00C.cbl} (CICS transaction {@code CC00}).
 */
@Service
public class SignonService {

    public static final String MSG_ENTER_USER_ID = "Please enter User ID ...";
    public static final String MSG_ENTER_PASSWORD = "Please enter Password ...";
    public static final String MSG_USER_NOT_FOUND = "User not found. Try again ...";
    public static final String MSG_WRONG_PASSWORD = "Wrong Password. Try again ...";
    public static final String MSG_TOO_MANY_ATTEMPTS = "Too many failed sign-in attempts. Please try again later.";
    public static final String MSG_THANK_YOU = "Thank you for using CardDemo application ...";

    static final int MAX_FAILED_ATTEMPTS = 5;
    static final Duration ATTEMPT_WINDOW = Duration.ofMinutes(5);
    private static final int MAX_TRACKED_KEYS = 10_000;

    public record SignonResult(
            boolean authenticated,
            String message,
            SessionContext session,
            String targetProgram,
            String targetTranId) {

        public static SignonResult failure(String message) {
            return new SignonResult(false, message, null, "COSGN00C", "CC00");
        }

        public static SignonResult success(SessionContext session) {
            return new SignonResult(true, "", session, session.currentProgram(), session.currentTranId());
        }
    }

    private final UserSecurityRepository userSecurityRepository;
    private final SessionStore sessionStore;
    private final ConcurrentHashMap<String, Deque<Instant>> failedAttempts = new ConcurrentHashMap<>();

    public SignonService(UserSecurityRepository userSecurityRepository, SessionStore sessionStore) {
        this.userSecurityRepository = userSecurityRepository;
        this.sessionStore = sessionStore;
    }

    public SignonResult signon(String rawUserId, String rawPassword) {
        if (rawUserId == null || rawUserId.trim().isEmpty()) {
            return SignonResult.failure(MSG_ENTER_USER_ID);
        }
        if (rawPassword == null || rawPassword.trim().isEmpty()) {
            return SignonResult.failure(MSG_ENTER_PASSWORD);
        }

        // COSGN00C uppercases both User ID and Password before reading USRSEC
        String normalizedUserId = rawUserId.trim().toUpperCase(Locale.ROOT);
        String normalizedPassword = rawPassword.trim().toUpperCase(Locale.ROOT);

        if (isRateLimited(normalizedUserId)) {
            return SignonResult.failure(MSG_TOO_MANY_ATTEMPTS);
        }

        Optional<UserSecurity> found = userSecurityRepository.findById(normalizedUserId);
        if (found.isEmpty()) {
            recordFailure(normalizedUserId);
            return SignonResult.failure(MSG_USER_NOT_FOUND);
        }

        UserSecurity user = found.get();
        if (!normalizedPassword.equals(user.getPassword())) {
            recordFailure(normalizedUserId);
            return SignonResult.failure(MSG_WRONG_PASSWORD);
        }

        failedAttempts.remove(normalizedUserId);

        boolean isAdmin = "A".equalsIgnoreCase(user.getUserType());
        String targetProgram = isAdmin ? "COADM01C" : "COMEN01C";
        String targetTranId = isAdmin ? "CA00" : "CM00";
        SessionContext ctx = sessionStore.create(user.getUserId(), user.getUserType(), targetProgram, targetTranId);
        return SignonResult.success(ctx);
    }

    public String signoff(String sessionToken) {
        sessionStore.remove(sessionToken);
        return MSG_THANK_YOU;
    }

    private boolean isRateLimited(String userId) {
        Deque<Instant> timestamps = failedAttempts.get(userId);
        if (timestamps == null) {
            return false;
        }
        Instant cutoff = Instant.now().minus(ATTEMPT_WINDOW);
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
                timestamps.pollFirst();
            }
            return timestamps.size() >= MAX_FAILED_ATTEMPTS;
        }
    }

    private void recordFailure(String userId) {
        Instant now = Instant.now();
        Instant cutoff = now.minus(ATTEMPT_WINDOW);
        if (failedAttempts.size() >= MAX_TRACKED_KEYS && !failedAttempts.containsKey(userId)) {
            failedAttempts.clear();
        }
        Deque<Instant> timestamps = failedAttempts.computeIfAbsent(userId, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
                timestamps.pollFirst();
            }
            timestamps.addLast(now);
        }
    }
}
