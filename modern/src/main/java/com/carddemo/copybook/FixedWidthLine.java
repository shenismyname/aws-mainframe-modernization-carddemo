package com.carddemo.copybook;

import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

public final class FixedWidthLine {

    public static final Charset EBCDIC_CP037 = Charset.forName("Cp037");

    private FixedWidthLine() {
    }

    public static String normalize(String record, int expectedLength) {
        if (record == null) {
            throw new IllegalArgumentException("Record must not be null");
        }
        if (record.length() == expectedLength) {
            return record;
        }
        if (record.length() < expectedLength) {
            return record + " ".repeat(expectedLength - record.length());
        }
        return record.substring(0, expectedLength);
    }

    public static String sliceTrimRight(String line, int start, int length) {
        String s = line.substring(start, start + length);
        int end = s.length();
        while (end > 0 && s.charAt(end - 1) == ' ') {
            end--;
        }
        return s.substring(0, end);
    }

    public static long sliceLong(String line, int start, int length) {
        String s = line.substring(start, start + length).trim();
        return s.isEmpty() ? 0L : Long.parseLong(s);
    }

    public static int sliceInt(String line, int start, int length) {
        String s = line.substring(start, start + length).trim();
        return s.isEmpty() ? 0 : Integer.parseInt(s);
    }

    public static String padRight(String value, int length) {
        String s = value == null ? "" : value;
        if (s.length() > length) {
            throw new IllegalArgumentException("Value '" + s + "' exceeds fixed width " + length);
        }
        return s + " ".repeat(length - s.length());
    }

    public static String padZeroLong(long value, int length) {
        String s = Long.toString(value);
        if (s.length() > length) {
            throw new IllegalArgumentException("Numeric value " + value + " exceeds PIC 9(" + length + ")");
        }
        return "0".repeat(length - s.length()) + s;
    }

    public static String padZeroInt(int value, int length) {
        return padZeroLong(value, length);
    }

    public static List<String> decodeEbcdicRecords(byte[] rawBytes, int recordLength) {
        if (rawBytes.length % recordLength != 0) {
            throw new IllegalArgumentException(
                    "EBCDIC byte length " + rawBytes.length + " is not a multiple of record length " + recordLength);
        }
        int count = rawBytes.length / recordLength;
        List<String> records = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            records.add(new String(rawBytes, i * recordLength, recordLength, EBCDIC_CP037));
        }
        return records;
    }
}
