package com.carddemo.auth;

/**
 * Mirrors {@code CARDDEMO-COMMAREA} ({@code app/cpy/COCOM01Y.cpy}) for authenticated sessions.
 */
public record SessionContext(
        String sessionToken,
        String userId,
        String userType,
        String currentProgram,
        String currentTranId) {

    public boolean isAdmin() {
        return "A".equalsIgnoreCase(userType);
    }

    public boolean isRegularUser() {
        return "U".equalsIgnoreCase(userType);
    }
}
