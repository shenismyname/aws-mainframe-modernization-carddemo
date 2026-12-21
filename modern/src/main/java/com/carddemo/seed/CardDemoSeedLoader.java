package com.carddemo.seed;

import com.carddemo.copybook.CopybookCodec;
import com.carddemo.copybook.CoreCopybookCodecs;
import com.carddemo.copybook.FixedWidthLine;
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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads the CardDemo seed datasets from app/data/ (ASCII flat files and EBCDIC USRSEC)
 * into PostgreSQL using the fixed-width copybook codecs.
 */
@Service
public class CardDemoSeedLoader {

    private final UserSecurityRepository userSecurityRepository;
    private final CustomerRepository customerRepository;
    private final AccountRepository accountRepository;
    private final CardRepository cardRepository;
    private final CardXrefRepository cardXrefRepository;
    private final TransactionTypeRepository transactionTypeRepository;
    private final TransactionCategoryRepository transactionCategoryRepository;
    private final DisclosureGroupRepository disclosureGroupRepository;
    private final TransactionCategoryBalanceRepository transactionCategoryBalanceRepository;
    private final TransactionRepository transactionRepository;

    public CardDemoSeedLoader(
            UserSecurityRepository userSecurityRepository,
            CustomerRepository customerRepository,
            AccountRepository accountRepository,
            CardRepository cardRepository,
            CardXrefRepository cardXrefRepository,
            TransactionTypeRepository transactionTypeRepository,
            TransactionCategoryRepository transactionCategoryRepository,
            DisclosureGroupRepository disclosureGroupRepository,
            TransactionCategoryBalanceRepository transactionCategoryBalanceRepository,
            TransactionRepository transactionRepository
    ) {
        this.userSecurityRepository = userSecurityRepository;
        this.customerRepository = customerRepository;
        this.accountRepository = accountRepository;
        this.cardRepository = cardRepository;
        this.cardXrefRepository = cardXrefRepository;
        this.transactionTypeRepository = transactionTypeRepository;
        this.transactionCategoryRepository = transactionCategoryRepository;
        this.disclosureGroupRepository = disclosureGroupRepository;
        this.transactionCategoryBalanceRepository = transactionCategoryBalanceRepository;
        this.transactionRepository = transactionRepository;
    }

    @Transactional
    public SeedLoadSummary loadFromDataDirectory(Path appDataDir) throws IOException {
        Path asciiDir = appDataDir.resolve("ASCII");
        Path ebcdicDir = appDataDir.resolve("EBCDIC");

        var users = readEbcdic(
                ebcdicDir.resolve("AWS.M2.CARDDEMO.USRSEC.PS"),
                CoreCopybookCodecs.USER_SECURITY);
        var customers = readAscii(asciiDir.resolve("custdata.txt"), CoreCopybookCodecs.CUSTOMER);
        var accounts = readAscii(asciiDir.resolve("acctdata.txt"), CoreCopybookCodecs.ACCOUNT);
        var cards = readAscii(asciiDir.resolve("carddata.txt"), CoreCopybookCodecs.CARD);
        var xrefs = readAscii(asciiDir.resolve("cardxref.txt"), CoreCopybookCodecs.CARD_XREF);
        var tranTypes = readAscii(asciiDir.resolve("trantype.txt"), CoreCopybookCodecs.TRANSACTION_TYPE);
        var tranCats = readAscii(asciiDir.resolve("trancatg.txt"), CoreCopybookCodecs.TRANSACTION_CATEGORY);
        var discGrps = readAscii(asciiDir.resolve("discgrp.txt"), CoreCopybookCodecs.DISCLOSURE_GROUP);
        var tcatBals = readAscii(asciiDir.resolve("tcatbal.txt"), CoreCopybookCodecs.TRANSACTION_CATEGORY_BALANCE);
        var transactions = readAscii(asciiDir.resolve("dailytran.txt"), CoreCopybookCodecs.TRANSACTION);

        userSecurityRepository.saveAll(users);
        customerRepository.saveAll(customers);
        accountRepository.saveAll(accounts);
        cardRepository.saveAll(cards);
        cardXrefRepository.saveAll(xrefs);
        transactionTypeRepository.saveAll(tranTypes);
        transactionCategoryRepository.saveAll(tranCats);
        disclosureGroupRepository.saveAll(discGrps);
        transactionCategoryBalanceRepository.saveAll(tcatBals);
        transactionRepository.saveAll(transactions);

        return new SeedLoadSummary(
                users.size(),
                customers.size(),
                accounts.size(),
                cards.size(),
                xrefs.size(),
                tranTypes.size(),
                tranCats.size(),
                discGrps.size(),
                tcatBals.size(),
                transactions.size()
        );
    }

    private <T> List<T> readAscii(Path file, CopybookCodec<T> codec) throws IOException {
        return Files.readAllLines(file, StandardCharsets.US_ASCII).stream()
                .filter(line -> !line.isEmpty())
                .map(codec::parse)
                .toList();
    }

    private <T> List<T> readEbcdic(Path file, CopybookCodec<T> codec) throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        return FixedWidthLine.decodeEbcdicRecords(bytes, codec.recordLength()).stream()
                .map(codec::parse)
                .toList();
    }
}
