package com.carddemo.copybook;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class ZonedDecimalAndCopybookParityTest {

    private static final Path APP_DATA = Path.of("../app/data");

    @Test
    void parsesAndFormatsPositiveAndNegativeOverpunchedZonedDecimals() {
        assertThat(ZonedDecimal.parse("00000001940{", 2)).isEqualByComparingTo("194.00");
        assertThat(ZonedDecimal.parse("0000005047G", 2)).isEqualByComparingTo("504.77");
        assertThat(ZonedDecimal.parse("0000009190}", 2)).isEqualByComparingTo("-919.00");
        assertThat(ZonedDecimal.parse("0000000123R", 2)).isEqualByComparingTo("-12.39");
        assertThat(ZonedDecimal.parse("000000000000", 2)).isEqualByComparingTo("0.00");

        assertThat(ZonedDecimal.format(new BigDecimal("194.00"), 12, 2)).isEqualTo("00000001940{");
        assertThat(ZonedDecimal.format(new BigDecimal("504.77"), 11, 2)).isEqualTo("0000005047G");
        assertThat(ZonedDecimal.format(new BigDecimal("-919.00"), 11, 2)).isEqualTo("0000009190}");
        assertThat(ZonedDecimal.format(new BigDecimal("-12.39"), 11, 2)).isEqualTo("0000000123R");
    }

    @Test
    void roundTripsAllNineAsciiSeedFilesWithExactFieldParity() throws IOException {
        assertAsciiRoundTrip("acctdata.txt", CoreCopybookCodecs.ACCOUNT, 50);
        assertAsciiRoundTrip("carddata.txt", CoreCopybookCodecs.CARD, 50);
        assertAsciiRoundTrip("cardxref.txt", CoreCopybookCodecs.CARD_XREF, 50);
        assertAsciiRoundTrip("custdata.txt", CoreCopybookCodecs.CUSTOMER, 50);
        assertAsciiRoundTrip("dailytran.txt", CoreCopybookCodecs.TRANSACTION, 300);
        assertAsciiRoundTrip("discgrp.txt", CoreCopybookCodecs.DISCLOSURE_GROUP, 51);
        assertAsciiRoundTrip("tcatbal.txt", CoreCopybookCodecs.TRANSACTION_CATEGORY_BALANCE, 50);
        assertAsciiRoundTrip("trancatg.txt", CoreCopybookCodecs.TRANSACTION_CATEGORY, 18);
        assertAsciiRoundTrip("trantype.txt", CoreCopybookCodecs.TRANSACTION_TYPE, 7);
    }

    @Test
    void roundTripsEbcdicUserSecurityFileByteForByte() throws IOException {
        byte[] raw = Files.readAllBytes(APP_DATA.resolve("EBCDIC/AWS.M2.CARDDEMO.USRSEC.PS"));
        List<String> records = FixedWidthLine.decodeEbcdicRecords(raw, CoreCopybookCodecs.USER_SECURITY.recordLength());
        assertThat(records).hasSize(10);

        for (int i = 0; i < records.size(); i++) {
            String rec = records.get(i);
            var parsed = CoreCopybookCodecs.USER_SECURITY.parse(rec);
            String formatted = CoreCopybookCodecs.USER_SECURITY.format(parsed);
            assertThat(formatted)
                    .as("USRSEC record %d", i)
                    .isEqualTo(rec);
        }
    }

    private <T> void assertAsciiRoundTrip(String fileName, CopybookCodec<T> codec, int expectedRows)
            throws IOException {
        List<String> lines = Files.readAllLines(APP_DATA.resolve("ASCII").resolve(fileName), StandardCharsets.US_ASCII)
                .stream()
                .filter(l -> !l.isEmpty())
                .toList();
        assertThat(lines).as(fileName + " row count").hasSize(expectedRows);

        for (int i = 0; i < lines.size(); i++) {
            String normalized = FixedWidthLine.normalize(lines.get(i), codec.recordLength());
            T entity = codec.parse(normalized);
            String formatted = codec.format(entity);

            assertThat(formatted).hasSize(codec.recordLength());
            assertThat(formatted.substring(0, codec.dataLength()))
                    .as("%s row %d data payload", fileName, i)
                    .isEqualTo(normalized.substring(0, codec.dataLength()));
        }
    }
}
