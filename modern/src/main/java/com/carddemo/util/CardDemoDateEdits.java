package com.carddemo.util;

import java.time.LocalDate;
import java.util.Locale;

/**
 * Reusable date edit logic from {@code app/cpy/CSUTLDPY.cpy} and
 * {@code app/cpy/CSUTLDWY.cpy} (used by {@code COACTUPC} and other screens).
 */
public final class CardDemoDateEdits {

    public record EditResult(boolean valid, String errorMessage, LocalDate parsedDate) {
        public static EditResult ok(LocalDate date) {
            return new EditResult(true, null, date);
        }

        public static EditResult error(String message) {
            return new EditResult(false, message, null);
        }
    }

    private CardDemoDateEdits() {
    }

    /**
     * Mirrors {@code EDIT-DATE-CCYYMMDD} from {@code CSUTLDPY.cpy}.
     */
    public static EditResult editDateCcyymmdd(String fieldName, String yearRaw, String monthRaw, String dayRaw) {
        String name = fieldName == null ? "" : fieldName.trim();

        // EDIT-YEAR-CCYY
        if (isBlankOrNull(yearRaw)) {
            return EditResult.error(name + " : Year must be supplied.");
        }
        String yearTrim = yearRaw.trim();
        if (yearTrim.length() != 4 || !isAllDigits(yearTrim)) {
            return EditResult.error(name + " must be 4 digit number.");
        }
        int century = Integer.parseInt(yearTrim.substring(0, 2));
        if (century != 19 && century != 20) {
            return EditResult.error(name + " : Century is not valid.");
        }

        // EDIT-MONTH
        if (isBlankOrNull(monthRaw)) {
            return EditResult.error(name + " : Month must be supplied.");
        }
        String monthTrim = monthRaw.trim();
        if (!isAllDigits(monthTrim)) {
            return EditResult.error(name + ": Month must be a number between 1 and 12.");
        }
        int month = Integer.parseInt(monthTrim);
        if (month < 1 || month > 12) {
            return EditResult.error(name + ": Month must be a number between 1 and 12.");
        }

        // EDIT-DAY
        if (isBlankOrNull(dayRaw)) {
            return EditResult.error(name + " : Day must be supplied.");
        }
        String dayTrim = dayRaw.trim();
        if (!isAllDigits(dayTrim)) {
            return EditResult.error(name + ":day must be a number between 1 and 31.");
        }
        int day = Integer.parseInt(dayTrim);
        if (day < 1 || day > 31) {
            return EditResult.error(name + ":day must be a number between 1 and 31.");
        }

        // EDIT-DAY-MONTH-YEAR
        int year = Integer.parseInt(yearTrim);
        boolean is31DayMonth = month == 1 || month == 3 || month == 5 || month == 7
                || month == 8 || month == 10 || month == 12;
        if (!is31DayMonth && day == 31) {
            return EditResult.error(name + ":Cannot have 31 days in this month.");
        }
        if (month == 2 && day == 30) {
            return EditResult.error(name + ":Cannot have 30 days in this month.");
        }
        if (month == 2 && day == 29) {
            int yy = year % 100;
            int divisor = (yy == 0) ? 400 : 4;
            if (year % divisor != 0) {
                return EditResult.error(name + ":Not a leap year.Cannot have 29 days in this month.");
            }
        }

        // EDIT-DATE-LE (CALL 'CSUTLDTC')
        String ccyymmdd = String.format(Locale.ROOT, "%04d%02d%02d", year, month, day);
        DateValidationResult leResult = CeedaysDateValidator.validate(ccyymmdd, "YYYYMMDD");
        if (!leResult.isValid()) {
            return EditResult.error(String.format(Locale.ROOT,
                    "%s validation error Sev code: %04d Message code: %04d",
                    name, leResult.severity(), leResult.messageCode()));
        }

        return EditResult.ok(LocalDate.of(year, month, day));
    }

    /**
     * Mirrors {@code EDIT-DATE-OF-BIRTH} from {@code CSUTLDPY.cpy}: DOB must be strictly before today.
     */
    public static EditResult editDateOfBirth(String fieldName, LocalDate dateOfBirth, LocalDate today) {
        String name = fieldName == null ? "" : fieldName.trim();
        if (dateOfBirth == null || today == null || !today.isAfter(dateOfBirth)) {
            return EditResult.error(name + ":cannot be in the future ");
        }
        return EditResult.ok(dateOfBirth);
    }

    private static boolean isBlankOrNull(String s) {
        return s == null || s.trim().isEmpty();
    }

    private static boolean isAllDigits(String s) {
        if (s.isEmpty()) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }
}
