package com.carddemo.batch;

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
import com.carddemo.util.DateFormatConverter;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Java equivalent of the read-only master and verification batch programs:
 * {@code CBACT01C} (READACCT), {@code CBACT02C} (READCARD), {@code CBACT03C} (READXREF),
 * {@code CBCUS01C} (READCUST), and {@code CBTRN01C}.
 */
@Service
public class MasterReadBatchService {

    public record AccountExtractRow(
            Long acctId,
            String compactOpenDate,
            String compactReissueDate,
            String fixedWidthRecord) {
    }

    public record DailyTransactionVerificationReport(
            int totalChecked,
            int verifiedCount,
            int unverifiedCardCount,
            int missingAccountCount,
            List<String> messages) {
    }

    private final AccountRepository accountRepository;
    private final CardRepository cardRepository;
    private final CardXrefRepository cardXrefRepository;
    private final CustomerRepository customerRepository;
    private final TransactionRepository transactionRepository;

    public MasterReadBatchService(
            AccountRepository accountRepository,
            CardRepository cardRepository,
            CardXrefRepository cardXrefRepository,
            CustomerRepository customerRepository,
            TransactionRepository transactionRepository) {
        this.accountRepository = accountRepository;
        this.cardRepository = cardRepository;
        this.cardXrefRepository = cardXrefRepository;
        this.customerRepository = customerRepository;
        this.transactionRepository = transactionRepository;
    }

    /**
     * Mirrors {@code CBACT01C.cbl} (reads ACCTFILE sequentially and reformats dates via COBDATFT).
     */
    @Transactional(readOnly = true)
    public List<AccountExtractRow> readAllAccounts() {
        List<Account> accounts = accountRepository.findAll(Sort.by(Sort.Direction.ASC, "acctId"));
        return accounts.stream()
                .map(a -> new AccountExtractRow(
                        a.getAcctId(),
                        DateFormatConverter.convert('2', a.getOpenDate(), '2').outputDate(),
                        DateFormatConverter.convert('2', a.getReissueDate(), '2').outputDate(),
                        CoreCopybookCodecs.ACCOUNT.format(a)))
                .toList();
    }

    /**
     * Mirrors {@code CBACT02C.cbl} (reads CARDFILE sequentially).
     */
    @Transactional(readOnly = true)
    public List<Card> readAllCards() {
        return cardRepository.findAll(Sort.by(Sort.Direction.ASC, "cardNum"));
    }

    /**
     * Mirrors {@code CBACT03C.cbl} (reads XREFFILE sequentially).
     */
    @Transactional(readOnly = true)
    public List<CardXref> readAllCardXrefs() {
        return cardXrefRepository.findAll(Sort.by(Sort.Direction.ASC, "cardNum"));
    }

    /**
     * Mirrors {@code CBCUS01C.cbl} (reads CUSTFILE sequentially).
     */
    @Transactional(readOnly = true)
    public List<Customer> readAllCustomers() {
        return customerRepository.findAll(Sort.by(Sort.Direction.ASC, "custId"));
    }

    /**
     * Mirrors {@code CBTRN01C.cbl} (verifies daily transactions against XREFFILE and ACCTFILE).
     */
    @Transactional(readOnly = true)
    public DailyTransactionVerificationReport verifyDailyTransactions(List<Transaction> dailyTransactions) {
        int verified = 0;
        int unverifiedCards = 0;
        int missingAccounts = 0;
        List<String> messages = new ArrayList<>();

        for (Transaction tx : dailyTransactions) {
            Optional<CardXref> xrefOpt = cardXrefRepository.findById(tx.getCardNum());
            if (xrefOpt.isEmpty()) {
                unverifiedCards++;
                messages.add("CARD NUMBER " + tx.getCardNum()
                        + " COULD NOT BE VERIFIED. SKIPPING TRANSACTION ID-" + tx.getTranId());
                continue;
            }
            Long acctId = xrefOpt.get().getAcctId();
            if (!accountRepository.existsById(acctId)) {
                missingAccounts++;
                messages.add("ACCOUNT " + acctId + " NOT FOUND");
                continue;
            }
            verified++;
        }

        return new DailyTransactionVerificationReport(
                dailyTransactions.size(), verified, unverifiedCards, missingAccounts, messages);
    }

    @Transactional(readOnly = true)
    public DailyTransactionVerificationReport verifyStoredTransactions() {
        return verifyDailyTransactions(transactionRepository.findAll(Sort.by(Sort.Direction.ASC, "tranId")));
    }
}
