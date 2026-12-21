package com.carddemo.migration;

import com.carddemo.copybook.CoreCopybookCodecs;
import com.carddemo.domain.Account;
import com.carddemo.domain.Card;
import com.carddemo.domain.CardXref;
import com.carddemo.domain.Customer;
import com.carddemo.domain.Transaction;
import com.carddemo.repository.AccountRepository;
import com.carddemo.repository.CardRepository;
import com.carddemo.repository.CardXrefRepository;
import com.carddemo.repository.CustomerRepository;
import com.carddemo.repository.TransactionRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Java equivalent of {@code app/cbl/CBEXPORT.cbl} and {@code app/cbl/CBIMPORT.cbl}
 * ({@code CVEXPORT.cpy} multi-record branch migration export/import).
 */
@Service
public class BranchMigrationService {

    public static final char TYPE_CUSTOMER = 'C';
    public static final char TYPE_ACCOUNT = 'A';
    public static final char TYPE_XREF = 'X';
    public static final char TYPE_TRANSACTION = 'T';
    public static final char TYPE_CARD = 'D';

    private static final DateTimeFormatter COBOL_TS_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd-HH.mm.ss'.000000'");

    public record ExportRecord(
            char recordType,
            String exportTimestamp,
            long sequenceNum,
            String branchId,
            String regionCode,
            String payload) {
    }

    public record ExportSummary(
            int customersExported,
            int accountsExported,
            int xrefsExported,
            int transactionsExported,
            int cardsExported,
            List<ExportRecord> records) {
    }

    public record ImportSummary(
            int customersImported,
            int accountsImported,
            int xrefsImported,
            int transactionsImported,
            int cardsImported,
            int errorCount,
            List<String> errors) {
    }

    private final CustomerRepository customerRepository;
    private final AccountRepository accountRepository;
    private final CardXrefRepository cardXrefRepository;
    private final TransactionRepository transactionRepository;
    private final CardRepository cardRepository;

    public BranchMigrationService(
            CustomerRepository customerRepository,
            AccountRepository accountRepository,
            CardXrefRepository cardXrefRepository,
            TransactionRepository transactionRepository,
            CardRepository cardRepository) {
        this.customerRepository = customerRepository;
        this.accountRepository = accountRepository;
        this.cardXrefRepository = cardXrefRepository;
        this.transactionRepository = transactionRepository;
        this.cardRepository = cardRepository;
    }

    @Transactional(readOnly = true)
    public ExportSummary exportBranch(String branchId, String regionCode) {
        String ts = LocalDateTime.now().format(COBOL_TS_FMT);
        String branch = branchId == null ? "0001" : branchId;
        String region = regionCode == null ? "NORTH" : regionCode;

        List<ExportRecord> records = new ArrayList<>();
        long seq = 0;

        List<Customer> customers = customerRepository.findAll(Sort.by(Sort.Direction.ASC, "custId"));
        for (Customer c : customers) {
            records.add(new ExportRecord(TYPE_CUSTOMER, ts, ++seq, branch, region,
                    CoreCopybookCodecs.CUSTOMER.format(c)));
        }

        List<Account> accounts = accountRepository.findAll(Sort.by(Sort.Direction.ASC, "acctId"));
        for (Account a : accounts) {
            records.add(new ExportRecord(TYPE_ACCOUNT, ts, ++seq, branch, region,
                    CoreCopybookCodecs.ACCOUNT.format(a)));
        }

        List<CardXref> xrefs = cardXrefRepository.findAll(Sort.by(Sort.Direction.ASC, "cardNum"));
        for (CardXref x : xrefs) {
            records.add(new ExportRecord(TYPE_XREF, ts, ++seq, branch, region,
                    CoreCopybookCodecs.CARD_XREF.format(x)));
        }

        List<Transaction> transactions = transactionRepository.findAll(Sort.by(Sort.Direction.ASC, "tranId"));
        for (Transaction t : transactions) {
            records.add(new ExportRecord(TYPE_TRANSACTION, ts, ++seq, branch, region,
                    CoreCopybookCodecs.TRANSACTION.format(t)));
        }

        List<Card> cards = cardRepository.findAll(Sort.by(Sort.Direction.ASC, "cardNum"));
        for (Card d : cards) {
            records.add(new ExportRecord(TYPE_CARD, ts, ++seq, branch, region,
                    CoreCopybookCodecs.CARD.format(d)));
        }

        return new ExportSummary(
                customers.size(), accounts.size(), xrefs.size(), transactions.size(), cards.size(), records);
    }

    public ImportSummary importBranch(List<ExportRecord> records) {
        int customers = 0;
        int accounts = 0;
        int xrefs = 0;
        int transactions = 0;
        int cards = 0;
        List<String> errors = new ArrayList<>();

        for (ExportRecord rec : records) {
            try {
                switch (rec.recordType()) {
                    case TYPE_CUSTOMER -> {
                        requireLength(rec, CoreCopybookCodecs.CUSTOMER.recordLength());
                        customerRepository.saveAndFlush(CoreCopybookCodecs.CUSTOMER.parse(rec.payload()));
                        customers++;
                    }
                    case TYPE_ACCOUNT -> {
                        requireLength(rec, CoreCopybookCodecs.ACCOUNT.recordLength());
                        accountRepository.saveAndFlush(CoreCopybookCodecs.ACCOUNT.parse(rec.payload()));
                        accounts++;
                    }
                    case TYPE_XREF -> {
                        requireLength(rec, CoreCopybookCodecs.CARD_XREF.recordLength());
                        cardXrefRepository.saveAndFlush(CoreCopybookCodecs.CARD_XREF.parse(rec.payload()));
                        xrefs++;
                    }
                    case TYPE_TRANSACTION -> {
                        requireLength(rec, CoreCopybookCodecs.TRANSACTION.recordLength());
                        transactionRepository.saveAndFlush(CoreCopybookCodecs.TRANSACTION.parse(rec.payload()));
                        transactions++;
                    }
                    case TYPE_CARD -> {
                        requireLength(rec, CoreCopybookCodecs.CARD.recordLength());
                        cardRepository.saveAndFlush(CoreCopybookCodecs.CARD.parse(rec.payload()));
                        cards++;
                    }
                    default -> errors.add("Unknown export record type '" + rec.recordType()
                            + "' at sequence " + rec.sequenceNum());
                }
            } catch (RuntimeException ex) {
                errors.add("Failed importing record type '" + rec.recordType()
                        + "' at sequence " + rec.sequenceNum() + ": " + ex.getMessage());
            }
        }

        return new ImportSummary(customers, accounts, xrefs, transactions, cards, errors.size(), errors);
    }

    private static void requireLength(ExportRecord rec, int expectedLen) {
        if (rec.payload() == null || rec.payload().length() < expectedLen) {
            int actual = rec.payload() == null ? 0 : rec.payload().length();
            throw new IllegalArgumentException(
                    "Truncated payload: expected at least " + expectedLen + " chars, got " + actual);
        }
    }
}
