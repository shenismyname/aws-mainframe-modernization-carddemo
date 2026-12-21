package com.carddemo.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Duration;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SharedUtilitiesParityTest {

    @ParameterizedTest
    @CsvSource({
            "2024-02-29, YYYY-MM-DD, true, 0, 0",
            "2000-02-29, YYYY-MM-DD, true, 0, 0",
            "2023-02-29, YYYY-MM-DD, false, 3, 2508",
            "1900-02-29, YYYY-MM-DD, false, 3, 2508",
            "2022-04-31, YYYY-MM-DD, false, 3, 2508",
            "2022-13-01, YYYY-MM-DD, false, 3, 2517",
            "2022-00-10, YYYY-MM-DD, false, 3, 2517",
            "2022-07-19, YYYY-MM-DD, true, 0, 0",
            "20220719,   YYYYMMDD,   true, 0, 0",
            "1582-10-15, YYYY-MM-DD, true, 0, 0",
            "1582-10-14, YYYY-MM-DD, false, 3, 2513",
            "2022/07/19, YYYY-MM-DD, false, 3, 2520",
            "2022-AB-19, YYYY-MM-DD, false, 3, 2520",
            "2022-07,    YYYY-MM-DD, false, 3, 2507",
            "2022-07-19, BADMASK,    false, 3, 2518"
    })
    void ceedaysDateValidatorMatchesLegacyBehavior(
            String date, String mask, boolean expectedValid, int expectedSeverity, int expectedMsgCode) {
        DateValidationResult result = CeedaysDateValidator.validate(date, mask);
        assertThat(result.isValid()).isEqualTo(expectedValid);
        assertThat(result.severity()).isEqualTo(expectedSeverity);
        assertThat(result.messageCode()).isEqualTo(expectedMsgCode);
        assertThat(result.toCobolMessage()).hasSize(80);
    }

    @Test
    void ceedaysLilianEpochStartsAtOne() {
        DateValidationResult epoch = CeedaysDateValidator.validate("1582-10-15", "YYYY-MM-DD");
        assertThat(epoch.isValid()).isTrue();
        assertThat(epoch.lilianDay()).isEqualTo(1);
    }

    @Test
    void cardDemoDateEditsMatchCsutldpyMessages() {
        assertThat(CardDemoDateEdits.editDateCcyymmdd("Open Date", "", "01", "15").errorMessage())
                .isEqualTo("Open Date : Year must be supplied.");
        assertThat(CardDemoDateEdits.editDateCcyymmdd("Open Date", "1899", "01", "15").errorMessage())
                .isEqualTo("Open Date : Century is not valid.");
        assertThat(CardDemoDateEdits.editDateCcyymmdd("Open Date", "2023", "13", "01").errorMessage())
                .isEqualTo("Open Date: Month must be a number between 1 and 12.");
        assertThat(CardDemoDateEdits.editDateCcyymmdd("Open Date", "2023", "04", "31").errorMessage())
                .isEqualTo("Open Date:Cannot have 31 days in this month.");
        assertThat(CardDemoDateEdits.editDateCcyymmdd("Open Date", "2023", "02", "30").errorMessage())
                .isEqualTo("Open Date:Cannot have 30 days in this month.");
        assertThat(CardDemoDateEdits.editDateCcyymmdd("Open Date", "2023", "02", "29").errorMessage())
                .isEqualTo("Open Date:Not a leap year.Cannot have 29 days in this month.");

        CardDemoDateEdits.EditResult leap = CardDemoDateEdits.editDateCcyymmdd("Open Date", "2024", "02", "29");
        assertThat(leap.valid()).isTrue();
        assertThat(leap.parsedDate()).isEqualTo(LocalDate.of(2024, 2, 29));

        LocalDate today = LocalDate.of(2026, 12, 21);
        assertThat(CardDemoDateEdits.editDateOfBirth("Date of Birth", today, today).errorMessage())
                .isEqualTo("Date of Birth:cannot be in the future ");
        assertThat(CardDemoDateEdits.editDateOfBirth("Date of Birth", today.minusDays(1), today).valid())
                .isTrue();
    }

    @Test
    void dateFormatConverterMatchesCobdatftRules() {
        DateFormatConverter.ConversionResult toIso = DateFormatConverter.convert('1', "20220719", '1');
        assertThat(toIso.isSuccess()).isTrue();
        assertThat(toIso.outputDate()).isEqualTo("2022-07-19");

        DateFormatConverter.ConversionResult toCompact = DateFormatConverter.convert('2', "2022-07-19", '2');
        assertThat(toCompact.isSuccess()).isTrue();
        assertThat(toCompact.outputDate()).isEqualTo("20220719");

        // COBDATFT rejects already-hyphenated input for type 1 and mismatched outType
        assertThat(DateFormatConverter.convert('1', "2022-07-19", '1').errorMessage())
                .isEqualTo(DateFormatConverter.INVALID_INPUT);
        assertThat(DateFormatConverter.convert('1', "20220719", '2').errorMessage())
                .isEqualTo(DateFormatConverter.INVALID_INPUT);
        assertThat(DateFormatConverter.convert('2', "2022-07-19", '1').errorMessage())
                .isEqualTo(DateFormatConverter.INVALID_INPUT);
        assertThat(DateFormatConverter.convert('9', "20220719", '1').errorMessage())
                .isEqualTo(DateFormatConverter.INVALID_INPUT);
    }

    @Test
    void centisecondWaiterMatchesCobswaitAndMvswait() throws InterruptedException {
        AtomicLong sleptMillis = new AtomicLong();
        CentisecondWaiter waiter = new CentisecondWaiter(sleptMillis::addAndGet);

        Duration duration = waiter.waitFromParm("00000500");
        assertThat(duration).isEqualTo(Duration.ofSeconds(5));
        assertThat(sleptMillis.get()).isEqualTo(5000L);

        sleptMillis.set(0);
        assertThat(waiter.waitCentiseconds(0)).isEqualTo(Duration.ZERO);
        assertThat(sleptMillis.get()).isZero();

        assertThatThrownBy(() -> waiter.waitCentiseconds(-1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
