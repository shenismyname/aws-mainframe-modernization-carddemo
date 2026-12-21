package com.carddemo.util;

import com.carddemo.copybook.FixedWidthLine;

/**
 * Result of {@link CeedaysDateValidator}, mirroring {@code CSUTLDTC.cbl}
 * {@code WS-MESSAGE} / {@code LS-RESULT} (80 bytes) and {@code RETURN-CODE}.
 */
public record DateValidationResult(
        int severity,
        int messageCode,
        String resultLabel,
        String testDate,
        String maskUsed,
        int lilianDay) {

    public boolean isValid() {
        return severity == 0 && messageCode == 0;
    }

    /**
     * Formats the exact 80-character {@code LS-RESULT} layout from {@code CSUTLDTC.cbl}.
     */
    public String toCobolMessage() {
        StringBuilder sb = new StringBuilder(80);
        sb.append(FixedWidthLine.padZeroInt(severity, 4));
        sb.append("Mesg Code: ");
        sb.append(FixedWidthLine.padZeroInt(messageCode, 4));
        sb.append(' ');
        sb.append(FixedWidthLine.padRight(fit(resultLabel, 15), 15));
        sb.append(' ');
        sb.append("TstDate: ");
        sb.append(FixedWidthLine.padRight(fit(testDate, 10), 10));
        sb.append(' ');
        sb.append("Mask used:");
        sb.append(FixedWidthLine.padRight(fit(maskUsed, 10), 10));
        sb.append("    ");
        return sb.toString();
    }

    private static String fit(String value, int maxLen) {
        if (value == null) {
            return "";
        }
        return value.length() > maxLen ? value.substring(0, maxLen) : value;
    }
}
