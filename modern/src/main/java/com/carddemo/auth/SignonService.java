package com.carddemo.auth;

import com.carddemo.domain.UserSecurity;
import com.carddemo.repository.UserSecurityRepository;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Optional;

/**
 * Java equivalent of {@code app/cbl/COSGN00C.cbl} (CICS transaction {@code CC00}).
 */
@Service
public class SignonService {

    public static final String MSG_ENTER_USER_ID = "Please enter User ID ...";
    public static final String MSG_ENTER_PASSWORD = "Please enter Password ...";
    public static final String MSG_USER_NOT_FOUND = "User not found. Try again ...";
    public static final String MSG_WRONG_PASSWORD = "Wrong Password. Try again ...";
    public static final String MSG_THANK_YOU = "Thank you for using CardDemo application ...";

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

        Optional<UserSecurity> found = userSecurityRepository.findById(normalizedUserId);
        if (found.isEmpty()) {
            return SignonResult.failure(MSG_USER_NOT_FOUND);
        }

        UserSecurity user = found.get();
        if (!normalizedPassword.equals(user.getPassword())) {
            return SignonResult.failure(MSG_WRONG_PASSWORD);
        }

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
}
