package com.carddemo.menu;

import com.carddemo.auth.SessionContext;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Java equivalent of {@code app/cbl/COMEN01C.cbl} ({@code CM00}, {@code COMEN02Y.cpy})
 * and {@code app/cbl/COADM01C.cbl} ({@code CA00}, {@code COADM02Y.cpy}).
 */
@Service
public class MenuService {

    public static final String MSG_INVALID_OPTION = "Please enter a valid option number...";
    public static final String MSG_ADMIN_ONLY = "No access - Admin Only option... ";

    public record MenuSelectionResult(
            boolean accepted,
            String targetProgram,
            String message) {

        public static MenuSelectionResult ok(String targetProgram) {
            return new MenuSelectionResult(true, targetProgram, "");
        }

        public static MenuSelectionResult rejected(String message) {
            return new MenuSelectionResult(false, null, message);
        }
    }

    private final CardDemoFeatureFlags featureFlags;

    public MenuService(CardDemoFeatureFlags featureFlags) {
        this.featureFlags = featureFlags;
    }

    public List<MenuOption> getMainMenuOptions() {
        boolean authInstalled = featureFlags.isAuthorizationModuleEnabled();
        return List.of(
                new MenuOption(1, "Account View", "COACTVWC", "U", true),
                new MenuOption(2, "Account Update", "COACTUPC", "U", true),
                new MenuOption(3, "Credit Card List", "COCRDLIC", "U", true),
                new MenuOption(4, "Credit Card View", "COCRDSLC", "U", true),
                new MenuOption(5, "Credit Card Update", "COCRDUPC", "U", true),
                new MenuOption(6, "Transaction List", "COTRN00C", "U", true),
                new MenuOption(7, "Transaction View", "COTRN01C", "U", true),
                new MenuOption(8, "Transaction Add", "COTRN02C", "U", true),
                new MenuOption(9, "Transaction Reports", "CORPT00C", "U", true),
                new MenuOption(10, "Bill Payment", "COBIL00C", "U", true),
                new MenuOption(11, "Pending Authorization View", "COPAUS0C", "U", authInstalled)
        );
    }

    public List<MenuOption> getAdminMenuOptions() {
        boolean db2Installed = featureFlags.isDb2TransactionTypeModuleEnabled();
        return List.of(
                new MenuOption(1, "User List (Security)", "COUSR00C", "A", true),
                new MenuOption(2, "User Add (Security)", "COUSR01C", "A", true),
                new MenuOption(3, "User Update (Security)", "COUSR02C", "A", true),
                new MenuOption(4, "User Delete (Security)", "COUSR03C", "A", true),
                new MenuOption(5, "Transaction Type List/Update (Db2)", "COTRTLIC", "A", db2Installed),
                new MenuOption(6, "Transaction Type Maintenance (Db2)", "COTRTUPC", "A", db2Installed)
        );
    }

    public MenuSelectionResult selectMainMenuOption(SessionContext session, String rawOption) {
        Integer optionNumber = parseOptionNumber(rawOption);
        List<MenuOption> options = getMainMenuOptions();
        if (optionNumber == null || optionNumber < 1 || optionNumber > options.size()) {
            return MenuSelectionResult.rejected(MSG_INVALID_OPTION);
        }

        MenuOption selected = options.get(optionNumber - 1);
        if (session.isRegularUser() && "A".equalsIgnoreCase(selected.userType())) {
            return MenuSelectionResult.rejected(MSG_ADMIN_ONLY);
        }
        if ("COPAUS0C".equals(selected.programName()) && !selected.installed()) {
            return MenuSelectionResult.rejected(
                    "This option " + selected.name() + " is not installed...");
        }
        if (selected.programName().startsWith("DUMMY")) {
            return MenuSelectionResult.rejected(
                    "This option " + selected.name() + " is coming soon ...");
        }
        return MenuSelectionResult.ok(selected.programName());
    }

    public MenuSelectionResult selectAdminMenuOption(SessionContext session, String rawOption) {
        if (!session.isAdmin()) {
            return MenuSelectionResult.rejected(MSG_ADMIN_ONLY);
        }
        Integer optionNumber = parseOptionNumber(rawOption);
        List<MenuOption> options = getAdminMenuOptions();
        if (optionNumber == null || optionNumber < 1 || optionNumber > options.size()) {
            return MenuSelectionResult.rejected(MSG_INVALID_OPTION);
        }

        MenuOption selected = options.get(optionNumber - 1);
        if (!selected.installed() || selected.programName().startsWith("DUMMY")) {
            return MenuSelectionResult.rejected("This option is not installed ...");
        }
        return MenuSelectionResult.ok(selected.programName());
    }

    private Integer parseOptionNumber(String rawOption) {
        if (rawOption == null || rawOption.trim().isEmpty()) {
            return null;
        }
        String trimmed = rawOption.trim();
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c < '0' || c > '9') {
                return null;
            }
        }
        try {
            return Integer.parseInt(trimmed);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
