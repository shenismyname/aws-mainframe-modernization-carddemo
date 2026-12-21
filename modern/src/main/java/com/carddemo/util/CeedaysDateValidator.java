package com.carddemo.util;

import java.time.LocalDate;
import java.time.Year;
import java.time.temporal.ChronoUnit;

/**
 * Java equivalent of {@code app/cbl/CSUTLDTC.cbl} (IBM LE {@code CEEDAYS} date validator).
 *
 * <p>Validates fixed-width date strings against CardDemo picture masks
 * ({@code YYYY-MM-DD}, {@code YYYYMMDD}, {@code MM/DD/YYYY}, {@code YYYY/MM/DD})
 * and returns the matching LE severity/message code, 15-char result label, and
 * Lilian day number (where 1582-10-15 = day 1).
 */
public final class CeedaysDateValidator {

    public static final int MSG_VALID = 0;
    public static final int MSG_INSUFFICIENT_DATA = 2507;   // 0x09CB
    public static final int MSG_BAD_DATE_VALUE = 2508;      // 0x09CC
    public static final int MSG_UNSUPP_RANGE = 2513;        // 0x09D1
    public static final int MSG_INVALID_MONTH = 2517;       // 0x09D5
    public static final int MSG_BAD_PIC_STRING = 2518;      // 0x09D6
    public static final int MSG_NON_NUMERIC_DATA = 2520;    // 0x09D8

    private static final LocalDate LILIAN_EPOCH = LocalDate.of(1582, 10, 15);

    private CeedaysDateValidator() {
    }

    public static DateValidationResult validate(String rawDate, String rawMask) {
        String date = rawDate == null ? "" : rawDate.trim();
        String mask = rawMask == null ? "" : rawMask.trim();

        if (mask.isEmpty()) {
            return error(MSG_BAD_PIC_STRING, "Bad Pic String ", date, mask);
        }

        int yearIdx;
        int monthIdx;
        int dayIdx;
        Character sep1 = null;
        int sep1Idx = -1;
        Character sep2 = null;
        int sep2Idx = -1;
        int requiredLength;

        switch (mask) {
            case "YYYYMMDD" -> {
                yearIdx = 0;
                monthIdx = 4;
                dayIdx = 6;
                requiredLength = 8;
            }
            case "YYYY-MM-DD" -> {
                yearIdx = 0;
                sep1 = '-';
                sep1Idx = 4;
                monthIdx = 5;
                sep2 = '-';
                sep2Idx = 7;
                dayIdx = 8;
                requiredLength = 10;
            }
            case "YYYY/MM/DD" -> {
                yearIdx = 0;
                sep1 = '/';
                sep1Idx = 4;
                monthIdx = 5;
                sep2 = '/';
                sep2Idx = 7;
                dayIdx = 8;
                requiredLength = 10;
            }
            case "MM/DD/YYYY" -> {
                monthIdx = 0;
                sep1 = '/';
                sep1Idx = 2;
                dayIdx = 3;
                sep2 = '/';
                sep2Idx = 5;
                yearIdx = 6;
                requiredLength = 10;
            }
            default -> {
                return error(MSG_BAD_PIC_STRING, "Bad Pic String ", date, mask);
            }
        }

        if (date.length() < requiredLength) {
            return error(MSG_INSUFFICIENT_DATA, "Insufficient", date, mask);
        }

        String candidate = date.substring(0, requiredLength);
        if (sep1 != null && candidate.charAt(sep1Idx) != sep1) {
            return error(MSG_NON_NUMERIC_DATA, "Nonnumeric data", date, mask);
        }
        if (sep2 != null && candidate.charAt(sep2Idx) != sep2) {
            return error(MSG_NON_NUMERIC_DATA, "Nonnumeric data", date, mask);
        }

        String yearStr = candidate.substring(yearIdx, yearIdx + 4);
        String monthStr = candidate.substring(monthIdx, monthIdx + 2);
        String dayStr = candidate.substring(dayIdx, dayIdx + 2);

        if (!isAllDigits(yearStr) || !isAllDigits(monthStr) || !isAllDigits(dayStr)) {
            return error(MSG_NON_NUMERIC_DATA, "Nonnumeric data", date, mask);
        }

        int year = Integer.parseInt(yearStr);
        int month = Integer.parseInt(monthStr);
        int day = Integer.parseInt(dayStr);

        if (month < 1 || month > 12) {
            return error(MSG_INVALID_MONTH, "Invalid month  ", date, mask);
        }

        int maxDay = maxDayOfMonth(year, month);
        if (day < 1 || day > maxDay) {
            return error(MSG_BAD_DATE_VALUE, "Datevalue error", date, mask);
        }

        LocalDate parsed = LocalDate.of(year, month, day);
        if (parsed.isBefore(LILIAN_EPOCH)) {
            return error(MSG_UNSUPP_RANGE, "Unsupp. Range  ", date, mask);
        }

        int lilian = Math.toIntExact(ChronoUnit.DAYS.between(LILIAN_EPOCH, parsed) + 1);
        return new DateValidationResult(0, MSG_VALID, "Date is valid", date, mask, lilian);
    }

    private static DateValidationResult error(int code, String label, String date, String mask) {
        return new DateValidationResult(3, code, label, date, mask, 0);
    }

    private static boolean isAllDigits(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return !s.isEmpty();
    }

    private static int maxDayOfMonth(int year, int month) {
        return switch (month) {
            case 2 -> Year.isLeap(year) ? 29 : 28;
            case 4, 6, 9, 11 -> 30;
            default -> 31;
        };
    }
}
