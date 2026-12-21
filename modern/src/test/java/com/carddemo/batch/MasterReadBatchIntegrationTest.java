package com.carddemo.batch;

import com.carddemo.TestcontainersConfiguration;
import com.carddemo.domain.Transaction;
import com.carddemo.seed.CardDemoSeedLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MasterReadBatchIntegrationTest {

    @Autowired
    private CardDemoSeedLoader seedLoader;

    @Autowired
    private MasterReadBatchService batchService;

    @BeforeEach
    void setup() throws Exception {
        seedLoader.loadFromDataDirectory(Path.of("..", "app", "data"));
    }

    @Test
    void readOnlyMasterJobsAndCbtrn01cMatchSeedDataset() {
        List<MasterReadBatchService.AccountExtractRow> accounts = batchService.readAllAccounts();
        assertThat(accounts).hasSize(50);
        assertThat(accounts.get(0).fixedWidthRecord()).hasSize(300);
        assertThat(accounts.get(0).compactOpenDate()).hasSize(8);

        assertThat(batchService.readAllCards()).hasSize(50);
        assertThat(batchService.readAllCardXrefs()).hasSize(50);
        assertThat(batchService.readAllCustomers()).hasSize(50);

        MasterReadBatchService.DailyTransactionVerificationReport report = batchService.verifyStoredTransactions();
        assertThat(report.totalChecked()).isGreaterThanOrEqualTo(300);
        assertThat(report.unverifiedCardCount()).isZero();
        assertThat(report.missingAccountCount()).isZero();

        // Synthetic invalid card number triggers exact CBTRN01C skip message
        Transaction badCardTx = new Transaction(
                "9999999999999999", "01", 1001, "ONLINE", "BAD CARD",
                new BigDecimal("10.00"), 1L, "M", "C", "00000",
                "9999999999999999", "2024-01-01-00.00.00.000000", "2024-01-01-00.00.00.000000");
        MasterReadBatchService.DailyTransactionVerificationReport badReport =
                batchService.verifyDailyTransactions(List.of(badCardTx));
        assertThat(badReport.unverifiedCardCount()).isEqualTo(1);
        assertThat(badReport.messages().get(0))
                .contains("CARD NUMBER 9999999999999999 COULD NOT BE VERIFIED. SKIPPING TRANSACTION ID-9999999999999999");
    }
}
