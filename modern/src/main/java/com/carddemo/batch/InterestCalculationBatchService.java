package com.carddemo.batch;

import com.carddemo.domain.Account;
import com.carddemo.domain.CardXref;
import com.carddemo.domain.DisclosureGroup;
import com.carddemo.domain.DisclosureGroupId;
import com.carddemo.domain.Transaction;
import com.carddemo.domain.TransactionCategoryBalance;
import com.carddemo.repository.AccountRepository;
import com.carddemo.repository.CardXrefRepository;
import com.carddemo.repository.DisclosureGroupRepository;
import com.carddemo.repository.TransactionCategoryBalanceRepository;
import com.carddemo.repository.TransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Java equivalent of {@code app/cbl/CBACT04C.cbl} ({@code INTCALC}):
 * computes monthly interest per account category balance using {@code disclosure_groups}
 * (with {@code DEFAULT} fallback), writes interest transactions, adds total interest
 * to {@code accounts.curr_bal}, and resets cycle credit/debit accumulators to zero.
 */
@Service
public class InterestCalculationBatchService {

    private static final BigDecimal TWELVE_HUNDRED = new BigDecimal("1200");
    private static final DateTimeFormatter COBOL_TS_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd-HH.mm.ss'.000000'");

    public record InterestRunResult(
            int accountsUpdated,
            int interestTransactionsCreated,
            BigDecimal totalInterestPosted,
            List<Transaction> interestTransactions) {
    }

    private final TransactionCategoryBalanceRepository tcatBalRepository;
    private final AccountRepository accountRepository;
    private final CardXrefRepository cardXrefRepository;
    private final DisclosureGroupRepository disclosureGroupRepository;
    private final TransactionRepository transactionRepository;

    public InterestCalculationBatchService(
            TransactionCategoryBalanceRepository tcatBalRepository,
            AccountRepository accountRepository,
            CardXrefRepository cardXrefRepository,
            DisclosureGroupRepository disclosureGroupRepository,
            TransactionRepository transactionRepository) {
        this.tcatBalRepository = tcatBalRepository;
        this.accountRepository = accountRepository;
        this.cardXrefRepository = cardXrefRepository;
        this.disclosureGroupRepository = disclosureGroupRepository;
        this.transactionRepository = transactionRepository;
    }

    @Transactional
    public InterestRunResult calculateMonthlyInterest(String parmDateYyyymmdd) {
        String datePrefix = (parmDateYyyymmdd == null || parmDateYyyymmdd.length() < 8)
                ? "20260101"
                : parmDateYyyymmdd.substring(0, 8);
        String nowTs = LocalDateTime.now().format(COBOL_TS_FMT);

        List<TransactionCategoryBalance> allBalances = new ArrayList<>(tcatBalRepository.findAll());
        allBalances.sort(Comparator
                .comparing((TransactionCategoryBalance b) -> b.getId().getAcctId())
                .thenComparing(b -> b.getId().getTypeCd())
                .thenComparing(b -> b.getId().getCatCd()));

        Map<Long, List<TransactionCategoryBalance>> byAccount = new LinkedHashMap<>();
        for (TransactionCategoryBalance bal : allBalances) {
            byAccount.computeIfAbsent(bal.getId().getAcctId(), k -> new ArrayList<>()).add(bal);
        }

        int accountsUpdated = 0;
        long tranSuffix = 0;
        BigDecimal grandTotalInterest = BigDecimal.ZERO;
        List<Transaction> createdTransactions = new ArrayList<>();

        for (Map.Entry<Long, List<TransactionCategoryBalance>> entry : byAccount.entrySet()) {
            Long acctId = entry.getKey();
            Optional<Account> acctOpt = accountRepository.findById(acctId);
            if (acctOpt.isEmpty()) {
                continue;
            }
            Account account = acctOpt.get();
            List<CardXref> xrefs = cardXrefRepository.findByAcctId(acctId);
            String cardNum = xrefs.isEmpty() ? "" : xrefs.get(0).getCardNum();

            BigDecimal accountTotalInterest = BigDecimal.ZERO;

            for (TransactionCategoryBalance bal : entry.getValue()) {
                BigDecimal rate = resolveInterestRate(
                        account.getGroupId(), bal.getId().getTypeCd(), bal.getId().getCatCd());
                if (rate.compareTo(BigDecimal.ZERO) == 0) {
                    continue;
                }

                // COBOL: COMPUTE WS-MONTHLY-INT = (TRAN-CAT-BAL * DIS-INT-RATE) / 1200
                BigDecimal monthlyInt = bal.getBalance()
                        .multiply(rate)
                        .divide(TWELVE_HUNDRED, 2, RoundingMode.DOWN);

                tranSuffix++;
                String tranId = datePrefix + String.format("%08d", tranSuffix);
                if (transactionRepository.existsById(tranId)) {
                    continue;
                }
                accountTotalInterest = accountTotalInterest.add(monthlyInt);
                Transaction interestTx = new Transaction(
                        tranId,
                        "01",
                        5,
                        "System",
                        "Int. for a/c " + String.format("%011d", acctId),
                        monthlyInt,
                        0L,
                        "",
                        "",
                        "",
                        cardNum,
                        nowTs,
                        nowTs);
                createdTransactions.add(transactionRepository.save(interestTx));
            }

            // 1050-UPDATE-ACCOUNT: add total interest & reset cycle credit/debit to 0
            account.setCurrBal(account.getCurrBal().add(accountTotalInterest));
            account.setCurrCycCredit(BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY));
            account.setCurrCycDebit(BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY));
            accountRepository.save(account);

            accountsUpdated++;
            grandTotalInterest = grandTotalInterest.add(accountTotalInterest);
        }

        return new InterestRunResult(
                accountsUpdated, createdTransactions.size(), grandTotalInterest, createdTransactions);
    }

    private BigDecimal resolveInterestRate(String groupId, String typeCd, Integer catCd) {
        Optional<DisclosureGroup> specific = disclosureGroupRepository.findById(
                new DisclosureGroupId(groupId, typeCd, catCd));
        if (specific.isPresent()) {
            return specific.get().getIntRate();
        }
        return disclosureGroupRepository.findById(new DisclosureGroupId("DEFAULT", typeCd, catCd))
                .map(DisclosureGroup::getIntRate)
                .orElse(BigDecimal.ZERO);
    }
}
