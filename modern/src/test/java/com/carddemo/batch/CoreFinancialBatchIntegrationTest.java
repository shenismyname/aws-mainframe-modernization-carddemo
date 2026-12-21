package com.carddemo.batch;

import com.carddemo.TestcontainersConfiguration;
import com.carddemo.domain.Account;
import com.carddemo.domain.CardXref;
import com.carddemo.domain.Transaction;
import com.carddemo.repository.AccountRepository;
import com.carddemo.repository.CardXrefRepository;
import com.carddemo.seed.CardDemoSeedLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class CoreFinancialBatchIntegrationTest {

    @Autowired
    private CardDemoSeedLoader seedLoader;

    @Autowired
    private DailyTransactionPostingBatchService postingService;

    @Autowired
    private InterestCalculationBatchService interestService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private CardXrefRepository cardXrefRepository;

    @BeforeEach
    void setup() throws Exception {
        seedLoader.loadFromDataDirectory(Path.of("..", "app", "data"));
    }

    @Test
    void cbtrn02cPostsValidTransactionsAndRejectsInvalidOnesWithExactCodes() {
        CardXref acct1Xref = cardXrefRepository.findByAcctId(1L).get(0);
        Account acct1Before = accountRepository.findById(1L).orElseThrow();
        BigDecimal balBefore = acct1Before.getCurrBal();

        Transaction validTx = new Transaction(
                "9000000000000001", "01", 1001, "POS", "VALID PURCHASE",
                new BigDecimal("25.00"), 100L, "SHOP", "NYC", "10001",
                acct1Xref.getCardNum(), "2022-01-15-10.00.00.000000", "2022-01-15-10.00.00.000000");

        Transaction badCardTx = new Transaction(
                "9000000000000002", "01", 1001, "POS", "BAD CARD",
                new BigDecimal("10.00"), 100L, "SHOP", "NYC", "10001",
                "9999999999999999", "2022-01-15-10.00.00.000000", "2022-01-15-10.00.00.000000");

        Transaction overlimitTx = new Transaction(
                "9000000000000003", "01", 1001, "POS", "OVERLIMIT",
                new BigDecimal("999999.00"), 100L, "SHOP", "NYC", "10001",
                acct1Xref.getCardNum(), "2022-01-15-10.00.00.000000", "2022-01-15-10.00.00.000000");

        Transaction expiredTx = new Transaction(
                "9000000000000004", "01", 1001, "POS", "AFTER EXPIRY",
                new BigDecimal("5.00"), 100L, "SHOP", "NYC", "10001",
                acct1Xref.getCardNum(), "2099-12-31-10.00.00.000000", "2099-12-31-10.00.00.000000");

        DailyTransactionPostingBatchService.PostingBatchResult result = postingService.postDailyTransactions(
                List.of(validTx, badCardTx, overlimitTx, expiredTx));

        assertThat(result.postedCount()).isEqualTo(1);
        assertThat(result.rejectedCount()).isEqualTo(3);
        assertThat(result.rejects())
                .extracting(DailyTransactionPostingBatchService.RejectedTransaction::reasonCode)
                .containsExactly(
                        DailyTransactionPostingBatchService.REJECT_INVALID_CARD,
                        DailyTransactionPostingBatchService.REJECT_OVERLIMIT,
                        DailyTransactionPostingBatchService.REJECT_AFTER_EXPIRATION);

        Account acct1After = accountRepository.findById(1L).orElseThrow();
        assertThat(acct1After.getCurrBal()).isEqualByComparingTo(balBefore.add(new BigDecimal("25.00")));
    }

    @Test
    void cbact04cCalculatesMonthlyInterestAndResetsCycleCounters() {
        InterestCalculationBatchService.InterestRunResult result =
                interestService.calculateMonthlyInterest("20261221");

        assertThat(result.accountsUpdated()).isEqualTo(50);
        assertThat(result.interestTransactionsCreated()).isGreaterThan(0);

        Account acct1After = accountRepository.findById(1L).orElseThrow();
        assertThat(acct1After.getCurrCycCredit()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(acct1After.getCurrCycDebit()).isEqualByComparingTo(BigDecimal.ZERO);
    }
}
