package com.carddemo.util;

/**
 * Java equivalent of {@code app/asm/COBDATFT.asm} and {@code app/cpy/CODATECN.cpy}.
 *
 * <p>Converts between compact {@code YYYYMMDD} and hyphenated {@code YYYY-MM-DD}
 * date representations following the exact input/output type rules of {@code COBDATFT}:
 * <ul>
 *   <li>{@code inType='1'}, {@code outType='1'}: {@code YYYYMMDD} -> {@code YYYY-MM-DD}
 *       (rejected if char at index 4 is {@code '-'} or {@code outType == '2'})</li>
 *   <li>{@code inType='2'}, {@code outType='2'}: {@code YYYY-MM-DD} -> {@code YYYYMMDD}
 *       (rejected if {@code outType == '1'})</li>
 *   <li>Any other combination returns {@code errorMessage = "INVALID INPUT"}.</li>
 * </ul>
 */
public final class DateFormatConverter {

    public static final char TYPE_YYYYMMDD_IN = '1';
    public static final char TYPE_YYYY_MM_DD_IN = '2';

    public static final char TYPE_YYYY_MM_DD_OUT = '1';
    public static final char TYPE_YYYYMMDD_OUT = '2';

    public static final String INVALID_INPUT = "INVALID INPUT";

    public record ConversionResult(String outputDate, String errorMessage) {
        public boolean isSuccess() {
            return errorMessage == null || errorMessage.isEmpty();
        }
    }

    private DateFormatConverter() {
    }

    public static ConversionResult convert(char inType, String inputDate, char outType) {
        String in = inputDate == null ? "" : inputDate;
        if (inType == TYPE_YYYYMMDD_IN) {
            if (in.length() < 8 || in.charAt(4) == '-' || outType == TYPE_YYYYMMDD_OUT) {
                return new ConversionResult("", INVALID_INPUT);
            }
            String formatted = in.substring(0, 4) + "-" + in.substring(4, 6) + "-" + in.substring(6, 8);
            return new ConversionResult(formatted, "");
        }
        if (inType == TYPE_YYYY_MM_DD_IN) {
            if (in.length() < 10 || outType == TYPE_YYYY_MM_DD_OUT) {
                return new ConversionResult("", INVALID_INPUT);
            }
            String formatted = in.substring(0, 4) + in.substring(5, 7) + in.substring(8, 10);
            return new ConversionResult(formatted, "");
        }
        return new ConversionResult("", INVALID_INPUT);
    }

    public static String toIsoDate(String yyyymmdd) {
        ConversionResult result = convert(TYPE_YYYYMMDD_IN, yyyymmdd, TYPE_YYYY_MM_DD_OUT);
        if (!result.isSuccess()) {
            throw new IllegalArgumentException("Invalid YYYYMMDD input: " + yyyymmdd);
        }
        return result.outputDate();
    }

    public static String toCompactDate(String yyyyMmDd) {
        ConversionResult result = convert(TYPE_YYYY_MM_DD_IN, yyyyMmDd, TYPE_YYYYMMDD_OUT);
        if (!result.isSuccess()) {
            throw new IllegalArgumentException("Invalid YYYY-MM-DD input: " + yyyyMmDd);
        }
        return result.outputDate();
    }
}
