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
        return signon(rawUserId, rawPassword, "local");
    }

    public SignonResult signon(String rawUserId, String rawPassword, String clientKey) {
        if (rawUserId == null || rawUserId.trim().isEmpty()) {
            return SignonResult.failure(MSG_ENTER_USER_ID);
        }
        if (rawPassword == null || rawPassword.trim().isEmpty()) {
            return SignonResult.failure(MSG_ENTER_PASSWORD);
        }

        // COSGN00C uppercases both User ID and Password before reading USRSEC
        String normalizedUserId = rawUserId.trim().toUpperCase(Locale.ROOT);
        String normalizedPassword = rawPassword.trim().toUpperCase(Locale.ROOT);
        String rateKey = (clientKey == null || clientKey.isBlank() ? "unknown" : clientKey.trim())
                + ":" + normalizedUserId;

        if (!tryAcquireAttempt(rateKey)) {
            return SignonResult.failure(MSG_TOO_MANY_ATTEMPTS);
        }

        Optional<UserSecurity> found = userSecurityRepository.findById(normalizedUserId);
        if (found.isEmpty()) {
            return SignonResult.failure(MSG_USER_NOT_FOUND);
        }

        UserSecurity user = found.get();
        if (!normalizedPassword.equals(user.getPassword())) {
            return SignonResult.failure(MSG_WRONG_PASSWORD);
        }

        failedAttempts.remove(rateKey);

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

    private boolean tryAcquireAttempt(String rateKey) {
        Instant now = Instant.now();
        Instant cutoff = now.minus(ATTEMPT_WINDOW);
        if (failedAttempts.size() >= MAX_TRACKED_KEYS && !failedAttempts.containsKey(rateKey)) {
            pruneExpired(cutoff);
            if (failedAttempts.size() >= MAX_TRACKED_KEYS) {
                return false;
            }
        }
        boolean[] allowed = {false};
        failedAttempts.compute(rateKey, (k, existing) -> {
            Deque<Instant> timestamps = existing == null ? new ArrayDeque<>() : existing;
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= MAX_FAILED_ATTEMPTS) {
                allowed[0] = false;
                return timestamps;
            }
            timestamps.addLast(now);
            allowed[0] = true;
            return timestamps;
        });
        return allowed[0];
    }

    private void pruneExpired(Instant cutoff) {
        failedAttempts.forEach((key, timestamps) -> failedAttempts.computeIfPresent(key, (k, deque) -> {
            while (!deque.isEmpty() && deque.peekFirst().isBefore(cutoff)) {
                deque.pollFirst();
            }
            return deque.isEmpty() ? null : deque;
        }));
    }
}
