package com.carddemo.migration;

import com.carddemo.TestcontainersConfiguration;
import com.carddemo.seed.CardDemoSeedLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class BranchMigrationIntegrationTest {

    @Autowired
    private CardDemoSeedLoader seedLoader;

    @Autowired
    private BranchMigrationService migrationService;

    @BeforeEach
    void setup() throws Exception {
        seedLoader.loadFromDataDirectory(Path.of("..", "app", "data"));
    }

    @Test
    void cbexportAndCbimportRoundTripAll5RecordTypesAndFlagUnknownTypes() {
        BranchMigrationService.ExportSummary exported = migrationService.exportBranch("0001", "NORTH");
        assertThat(exported.customersExported()).isEqualTo(50);
        assertThat(exported.accountsExported()).isEqualTo(50);
        assertThat(exported.xrefsExported()).isEqualTo(50);
        assertThat(exported.cardsExported()).isEqualTo(50);
        assertThat(exported.transactionsExported()).isGreaterThanOrEqualTo(300);

        List<BranchMigrationService.ExportRecord> withInvalid = new ArrayList<>(exported.records());
        withInvalid.add(new BranchMigrationService.ExportRecord(
                'Z', "2026-12-21-00.00.00.000000", 999999L, "0001", "NORTH", ""));

        BranchMigrationService.ImportSummary imported = migrationService.importBranch(withInvalid);
        assertThat(imported.customersImported()).isEqualTo(exported.customersExported());
        assertThat(imported.accountsImported()).isEqualTo(exported.accountsExported());
        assertThat(imported.xrefsImported()).isEqualTo(exported.xrefsExported());
        assertThat(imported.cardsImported()).isEqualTo(exported.cardsExported());
        assertThat(imported.transactionsImported()).isEqualTo(exported.transactionsExported());
        assertThat(imported.errorCount()).isEqualTo(1);
        assertThat(imported.errors().get(0)).contains("Unknown export record type 'Z'");
    }
}
