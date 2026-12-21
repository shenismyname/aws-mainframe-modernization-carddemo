package com.carddemo.seed;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.TestcontainersConfiguration;
import com.carddemo.repository.AccountRepository;
import com.carddemo.repository.CardRepository;
import com.carddemo.repository.CardXrefRepository;
import com.carddemo.repository.CustomerRepository;
import com.carddemo.repository.DisclosureGroupRepository;
import com.carddemo.repository.TransactionCategoryBalanceRepository;
import com.carddemo.repository.TransactionCategoryRepository;
import com.carddemo.repository.TransactionRepository;
import com.carddemo.repository.TransactionTypeRepository;
import com.carddemo.repository.UserSecurityRepository;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class CoreSchemaAndSeedLoaderIntegrationTest {

    @Autowired
    private CardDemoSeedLoader seedLoader;

    @Autowired
    private UserSecurityRepository userSecurityRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private CardRepository cardRepository;

    @Autowired
    private CardXrefRepository cardXrefRepository;

    @Autowired
    private TransactionTypeRepository transactionTypeRepository;

    @Autowired
    private TransactionCategoryRepository transactionCategoryRepository;

    @Autowired
    private DisclosureGroupRepository disclosureGroupRepository;

    @Autowired
    private TransactionCategoryBalanceRepository transactionCategoryBalanceRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Test
    void loadsAllCoreSeedDatasetsIdempotentlyAndSupportsAixQueries() throws IOException {
        Path appDataDir = Path.of("../app/data");

        SeedLoadSummary first = seedLoader.loadFromDataDirectory(appDataDir);
        SeedLoadSummary second = seedLoader.loadFromDataDirectory(appDataDir);

        assertThat(first).isEqualTo(second);
        assertThat(userSecurityRepository.count()).isEqualTo(10);
        assertThat(customerRepository.count()).isEqualTo(50);
        assertThat(accountRepository.count()).isEqualTo(50);
        assertThat(cardRepository.count()).isEqualTo(50);
        assertThat(cardXrefRepository.count()).isEqualTo(50);
        assertThat(transactionTypeRepository.count()).isEqualTo(7);
        assertThat(transactionCategoryRepository.count()).isEqualTo(18);
        assertThat(disclosureGroupRepository.count()).isEqualTo(51);
        assertThat(transactionCategoryBalanceRepository.count()).isEqualTo(50);
        assertThat(transactionRepository.count()).isEqualTo(300);

        var admin = userSecurityRepository.findById("ADMIN001").orElseThrow();
        assertThat(admin.getUserType()).isEqualTo("A");
        assertThat(admin.getFirstName()).isEqualTo("MARGARET");

        var customer1 = customerRepository.findById(1L).orElseThrow();
        assertThat(customer1.getSsn()).isEqualTo("020973888");
        assertThat(customer1.getFicoCreditScore()).isEqualTo(274);

        var account1 = accountRepository.findById(1L).orElseThrow();
        assertThat(account1.getCurrBal()).isEqualByComparingTo("194.00");
        assertThat(account1.getCreditLimit()).isEqualByComparingTo("2020.00");

        var negativeTran = transactionRepository.findById("0000000001774260").orElseThrow();
        assertThat(negativeTran.getAmount()).isEqualByComparingTo("-919.00");

        assertThat(cardRepository.findByAcctId(50L)).hasSize(1);
        assertThat(cardXrefRepository.findByAcctId(50L)).hasSize(1);
        assertThat(transactionCategoryBalanceRepository.findByIdAcctId(1L)).hasSize(1);
    }
}
