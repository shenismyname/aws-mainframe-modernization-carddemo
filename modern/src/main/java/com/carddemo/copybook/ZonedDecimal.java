package com.carddemo.copybook;

import java.math.BigDecimal;
import java.math.BigInteger;

/**
 * Parses and formats IBM COBOL signed zoned decimal fields (PIC S9(m)V9(n))
 * using standard EBCDIC-to-ASCII trailing overpunch encoding:
 * positive 0..9 -> '{', 'A'..'I'; negative 0..9 -> '}', 'J'..'R'.
 */
public final class ZonedDecimal {

    private static final char[] POSITIVE_OVERPUNCH = {'{', 'A', 'B', 'C', 'D', 'E', 'F', 'G', 'H', 'I'};
    private static final char[] NEGATIVE_OVERPUNCH = {'}', 'J', 'K', 'L', 'M', 'N', 'O', 'P', 'Q', 'R'};

    private ZonedDecimal() {
    }

    public static BigDecimal parse(String raw, int scale) {
        if (raw == null || raw.isEmpty()) {
            throw new IllegalArgumentException("Zoned decimal value must not be empty");
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return BigDecimal.ZERO.setScale(scale);
        }

        char last = trimmed.charAt(trimmed.length() - 1);
        boolean negative = false;
        char lastDigit;

        if (last >= '0' && last <= '9') {
            lastDigit = last;
        } else if (last == '{') {
            lastDigit = '0';
        } else if (last >= 'A' && last <= 'I') {
            lastDigit = (char) ('1' + (last - 'A'));
        } else if (last == '}') {
            negative = true;
            lastDigit = '0';
        } else if (last >= 'J' && last <= 'R') {
            negative = true;
            lastDigit = (char) ('1' + (last - 'J'));
        } else {
            throw new IllegalArgumentException("Invalid zoned decimal overpunch character '" + last + "' in: " + raw);
        }

        String digits = trimmed.substring(0, trimmed.length() - 1) + lastDigit;
        BigInteger unscaled = new BigInteger(digits);
        if (negative) {
            unscaled = unscaled.negate();
        }
        return new BigDecimal(unscaled, scale);
    }

    public static String format(BigDecimal value, int totalDigits, int scale) {
        BigDecimal scaled = (value == null ? BigDecimal.ZERO : value).setScale(scale);
        boolean negative = scaled.signum() < 0;
        BigInteger absUnscaled = scaled.unscaledValue().abs();
        String digits = absUnscaled.toString();
        if (digits.length() > totalDigits) {
            throw new IllegalArgumentException(
                    "Value " + value + " exceeds PIC S9(" + (totalDigits - scale) + ")V9(" + scale + ")");
        }
        String padded = "0".repeat(totalDigits - digits.length()) + digits;
        int lastDigit = padded.charAt(padded.length() - 1) - '0';
        char overpunch = negative ? NEGATIVE_OVERPUNCH[lastDigit] : POSITIVE_OVERPUNCH[lastDigit];
        return padded.substring(0, padded.length() - 1) + overpunch;
    }
}
