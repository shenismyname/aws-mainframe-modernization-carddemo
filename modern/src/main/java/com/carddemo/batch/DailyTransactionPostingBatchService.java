package com.carddemo.batch;

import com.carddemo.domain.Account;
import com.carddemo.domain.CardXref;
import com.carddemo.domain.Transaction;
import com.carddemo.domain.TransactionCategoryBalance;
import com.carddemo.domain.TransactionCategoryBalanceId;
import com.carddemo.repository.AccountRepository;
import com.carddemo.repository.CardXrefRepository;
import com.carddemo.repository.TransactionCategoryBalanceRepository;
import com.carddemo.repository.TransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Java equivalent of {@code app/cbl/CBTRN02C.cbl} ({@code POSTTRAN}):
 * validates daily transactions, posts valid ones to {@code transactions},
 * updates {@code accounts} and {@code transaction_category_balances}, and
 * collects rejected records with exact {@code DALYREJS} reason codes (100–103).
 */
@Service
public class DailyTransactionPostingBatchService {

    public static final int REJECT_INVALID_CARD = 100;
    public static final int REJECT_ACCOUNT_NOT_FOUND = 101;
    public static final int REJECT_OVERLIMIT = 102;
    public static final int REJECT_AFTER_EXPIRATION = 103;

    private static final DateTimeFormatter COBOL_TS_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd-HH.mm.ss'.000000'");

    public record RejectedTransaction(
            Transaction transaction,
            int reasonCode,
            String reasonDescription) {
    }

    public record PostingBatchResult(
            int totalRead,
            int postedCount,
            int rejectedCount,
            List<RejectedTransaction> rejects) {
    }

    private final CardXrefRepository cardXrefRepository;
    private final AccountRepository accountRepository;
    private final TransactionCategoryBalanceRepository tcatBalRepository;
    private final TransactionRepository transactionRepository;

    public DailyTransactionPostingBatchService(
            CardXrefRepository cardXrefRepository,
            AccountRepository accountRepository,
            TransactionCategoryBalanceRepository tcatBalRepository,
            TransactionRepository transactionRepository) {
        this.cardXrefRepository = cardXrefRepository;
        this.accountRepository = accountRepository;
        this.tcatBalRepository = tcatBalRepository;
        this.transactionRepository = transactionRepository;
    }

    @Transactional
    public PostingBatchResult postDailyTransactions(List<Transaction> dailyTransactions) {
        int posted = 0;
        List<RejectedTransaction> rejects = new ArrayList<>();
        String procTs = LocalDateTime.now().format(COBOL_TS_FMT);

        for (Transaction tx : dailyTransactions) {
            Optional<CardXref> xrefOpt = cardXrefRepository.findById(tx.getCardNum());
            if (xrefOpt.isEmpty()) {
                rejects.add(new RejectedTransaction(tx, REJECT_INVALID_CARD, "INVALID CARD NUMBER FOUND"));
                continue;
            }

            Long acctId = xrefOpt.get().getAcctId();
            Optional<Account> acctOpt = accountRepository.findById(acctId);
            if (acctOpt.isEmpty()) {
                rejects.add(new RejectedTransaction(tx, REJECT_ACCOUNT_NOT_FOUND, "ACCOUNT RECORD NOT FOUND"));
                continue;
            }

            Account acct = acctOpt.get();
            int failReason = 0;
            String failDesc = "";

            BigDecimal tempBal = acct.getCurrCycCredit()
                    .subtract(acct.getCurrCycDebit())
                    .add(tx.getAmount());
            if (acct.getCreditLimit().compareTo(tempBal) < 0) {
                failReason = REJECT_OVERLIMIT;
                failDesc = "OVERLIMIT TRANSACTION";
            }

            String origDate = tx.getOrigTs() != null && tx.getOrigTs().length() >= 10
                    ? tx.getOrigTs().substring(0, 10)
                    : "";
            if (acct.getExpirationDate().compareTo(origDate) < 0) {
                failReason = REJECT_AFTER_EXPIRATION;
                failDesc = "TRANSACTION RECEIVED AFTER ACCT EXPIRATION";
            }

            if (failReason != 0) {
                rejects.add(new RejectedTransaction(tx, failReason, failDesc));
                continue;
            }

            if (transactionRepository.existsById(tx.getTranId())) {
                rejects.add(new RejectedTransaction(tx, 104, "DUPLICATE TRANSACTION ID"));
                continue;
            }

            // 2700-UPDATE-TCATBAL
            TransactionCategoryBalanceId tcatId =
                    new TransactionCategoryBalanceId(acctId, tx.getTypeCd(), tx.getCatCd());
            TransactionCategoryBalance tcatBal = tcatBalRepository.findById(tcatId)
                    .orElseGet(() -> new TransactionCategoryBalance(tcatId, BigDecimal.ZERO));
            tcatBal.setBalance(tcatBal.getBalance().add(tx.getAmount()));
            tcatBalRepository.save(tcatBal);

            // 2800-UPDATE-ACCOUNT-REC
            acct.setCurrBal(acct.getCurrBal().add(tx.getAmount()));
            if (tx.getAmount().compareTo(BigDecimal.ZERO) >= 0) {
                acct.setCurrCycCredit(acct.getCurrCycCredit().add(tx.getAmount()));
            } else {
                acct.setCurrCycDebit(acct.getCurrCycDebit().add(tx.getAmount()));
            }
            accountRepository.save(acct);

            // 2900-WRITE-TRANSACTION-FILE
            Transaction postedTx = new Transaction(
                    tx.getTranId(),
                    tx.getTypeCd(),
                    tx.getCatCd(),
                    tx.getSource(),
                    tx.getDescription(),
                    tx.getAmount(),
                    tx.getMerchantId(),
                    tx.getMerchantName(),
                    tx.getMerchantCity(),
                    tx.getMerchantZip(),
                    tx.getCardNum(),
                    tx.getOrigTs(),
                    procTs);
            transactionRepository.save(postedTx);
            posted++;
        }

        return new PostingBatchResult(dailyTransactions.size(), posted, rejects.size(), rejects);
    }
}
