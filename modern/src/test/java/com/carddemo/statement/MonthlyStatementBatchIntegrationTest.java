package com.carddemo.statement;

import com.carddemo.TestcontainersConfiguration;
import com.carddemo.seed.CardDemoSeedLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MonthlyStatementBatchIntegrationTest {

    @Autowired
    private CardDemoSeedLoader seedLoader;

    @Autowired
    private MonthlyStatementBatchService statementService;

    @BeforeEach
    void setup() throws Exception {
        seedLoader.loadFromDataDirectory(Path.of("..", "app", "data"));
    }

    @Test
    void cbstm03aGeneratesPlainTextAndHtmlStatementsForAll50SeededCards() {
        MonthlyStatementBatchService.StatementBatchResult result = statementService.generateStatements();

        assertThat(result.statementCount()).isEqualTo(50);
        assertThat(result.statements()).hasSize(50);
        assertThat(result.combinedPlainText()).contains("TRANSACTION SUMMARY", "Total EXP:");
        assertThat(result.combinedHtml()).contains("<!DOCTYPE html>", "<section class=\"statement\"", "Total EXP");
    }
}
