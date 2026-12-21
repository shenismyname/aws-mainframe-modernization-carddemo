package com.carddemo.transaction;

import com.carddemo.domain.Account;
import com.carddemo.domain.CardXref;
import com.carddemo.domain.Transaction;
import com.carddemo.repository.AccountRepository;
import com.carddemo.repository.CardXrefRepository;
import com.carddemo.repository.TransactionRepository;
import com.carddemo.util.CeedaysDateValidator;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Java equivalent of {@code COTRN00C} (CT00 list), {@code COTRN01C} (CT01 view),
 * {@code COTRN02C} (CT02 add), and {@code COBIL00C} (CB00 bill payment).
 */
@Service
public class TransactionService {

    public static final int PAGE_SIZE = 10;

    public static final String MSG_TRAN_NOT_FOUND = "Transaction ID NOT found...";
    public static final String MSG_ACCT_OR_CARD_REQUIRED = "Account or Card Number must be entered...";
    public static final String MSG_ACCT_NOT_FOUND = "Account ID NOT found...";
    public static final String MSG_CARD_NOT_FOUND = "Card Number NOT found...";
    public static final String MSG_NOTHING_TO_PAY = "You have nothing to pay...";
    public static final String MSG_CONFIRM_PAYMENT = "Confirm to make a bill payment...";

    private static final DateTimeFormatter COBOL_TS_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd-HH.mm.ss'.000000'");

    public record TransactionListPage(
            int pageNumber,
            boolean hasNextPage,
            boolean hasPrevPage,
            List<Transaction> transactions) {
    }

    public record AddTransactionRequest(
            Long acctId,
            String cardNum,
            String typeCd,
            Integer catCd,
            String source,
            String description,
            BigDecimal amount,
            String origDate,
            String procDate,
            Long merchantId,
            String merchantName,
            String merchantCity,
            String merchantZip) {
    }

    public record TransactionResult(
            boolean success,
            int httpStatus,
            String message,
            Transaction transaction) {

        public static TransactionResult ok(int status, String message, Transaction tx) {
            return new TransactionResult(true, status, message, tx);
        }

        public static TransactionResult error(int status, String message) {
            return new TransactionResult(false, status, message, null);
        }
    }

    public record BillPayResult(
            boolean paid,
            int httpStatus,
            String message,
            BigDecimal balanceBefore,
            BigDecimal balanceAfter,
            Transaction paymentTransaction) {
    }

    private static final long TRAN_ID_ADVISORY_LOCK_KEY = 728_391_045L;

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final CardXrefRepository cardXrefRepository;
    private final EntityManager entityManager;

    public TransactionService(
            TransactionRepository transactionRepository,
            AccountRepository accountRepository,
            CardXrefRepository cardXrefRepository,
            EntityManager entityManager) {
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
        this.cardXrefRepository = cardXrefRepository;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public TransactionListPage listTransactions(String startTranId, int pageNumber) {
        int page = Math.max(1, pageNumber);
        PageRequest pageable = PageRequest.of(page - 1, PAGE_SIZE + 1);
        List<Transaction> rows = (startTranId == null || startTranId.isBlank())
                ? transactionRepository.findAllByOrderByTranIdAsc(pageable)
                : transactionRepository.findByTranIdGreaterThanEqualOrderByTranIdAsc(startTranId.trim(), pageable);
        boolean hasNext = rows.size() > PAGE_SIZE;
        List<Transaction> items = rows.stream().limit(PAGE_SIZE).toList();
        return new TransactionListPage(page, hasNext, page > 1, items);
    }

    @Transactional(readOnly = true)
    public Optional<Transaction> getTransaction(String tranId) {
        if (tranId == null || tranId.isBlank()) {
            return Optional.empty();
        }
        return transactionRepository.findById(tranId.trim());
    }

    @Transactional
    public TransactionResult addTransaction(AddTransactionRequest req) {
        if (req == null) {
            return TransactionResult.error(400, MSG_ACCT_OR_CARD_REQUIRED);
        }

        String resolvedCardNum;
        boolean hasAcct = req.acctId() != null && req.acctId() > 0;
        boolean hasCard = req.cardNum() != null && !req.cardNum().isBlank();
        if (hasAcct && hasCard) {
            Optional<CardXref> xref = cardXrefRepository.findById(req.cardNum().trim());
            if (xref.isEmpty()) {
                return TransactionResult.error(404, MSG_CARD_NOT_FOUND);
            }
            if (!req.acctId().equals(xref.get().getAcctId())) {
                return TransactionResult.error(400, "Account ID and Card Number do not match.");
            }
            resolvedCardNum = xref.get().getCardNum();
        } else if (hasAcct) {
            List<CardXref> xrefs = cardXrefRepository.findByAcctId(req.acctId());
            if (xrefs.isEmpty()) {
                return TransactionResult.error(404, MSG_ACCT_NOT_FOUND);
            }
            resolvedCardNum = xrefs.get(0).getCardNum();
        } else if (hasCard) {
            Optional<CardXref> xref = cardXrefRepository.findById(req.cardNum().trim());
            if (xref.isEmpty()) {
                return TransactionResult.error(404, MSG_CARD_NOT_FOUND);
            }
            resolvedCardNum = xref.get().getCardNum();
        } else {
            return TransactionResult.error(400, MSG_ACCT_OR_CARD_REQUIRED);
        }

        if (isBlank(req.typeCd()) || req.catCd() == null || isBlank(req.source())
                || isBlank(req.description()) || req.amount() == null) {
            return TransactionResult.error(400, "Type, Category, Source, Description, and Amount are required.");
        }
        if (!CeedaysDateValidator.validate(req.origDate(), "YYYY-MM-DD").isValid()) {
            return TransactionResult.error(400, "Orig Date - Not a valid date...");
        }
        if (!CeedaysDateValidator.validate(req.procDate(), "YYYY-MM-DD").isValid()) {
            return TransactionResult.error(400, "Proc Date - Not a valid date...");
        }
        if (req.merchantId() == null || isBlank(req.merchantName())
                || isBlank(req.merchantCity()) || isBlank(req.merchantZip())) {
            return TransactionResult.error(400, "Merchant ID, Name, City, and Zip are required.");
        }

        String nextTranId = nextTransactionId();
        Transaction tx = new Transaction(
                nextTranId,
                req.typeCd().trim(),
                req.catCd(),
                req.source().trim(),
                req.description().trim(),
                req.amount(),
                req.merchantId(),
                req.merchantName().trim(),
                req.merchantCity().trim(),
                req.merchantZip().trim(),
                resolvedCardNum,
                req.origDate().trim() + "-00.00.00.000000",
                req.procDate().trim() + "-00.00.00.000000");

        entityManager.persist(tx);
        entityManager.flush();
        return TransactionResult.ok(
                201,
                "Transaction added successfully. Your Tran ID is " + nextTranId + ".",
                tx);
    }

    @Transactional
    public BillPayResult payBill(Long acctId, boolean confirm) {
        if (acctId == null || acctId <= 0) {
            return new BillPayResult(false, 400, "Acct ID can NOT be empty...", null, null, null);
        }
        Optional<Account> acctOpt = confirm
                ? accountRepository.findByIdForUpdate(acctId)
                : accountRepository.findById(acctId);
        if (acctOpt.isEmpty()) {
            return new BillPayResult(false, 404, MSG_ACCT_NOT_FOUND, null, null, null);
        }
        Account account = acctOpt.get();
        BigDecimal currBal = account.getCurrBal();
        if (currBal.compareTo(BigDecimal.ZERO) <= 0) {
            return new BillPayResult(false, 400, MSG_NOTHING_TO_PAY, currBal, currBal, null);
        }
        if (!confirm) {
            return new BillPayResult(false, 200, MSG_CONFIRM_PAYMENT, currBal, currBal, null);
        }

        List<CardXref> xrefs = cardXrefRepository.findByAcctId(acctId);
        if (xrefs.isEmpty()) {
            return new BillPayResult(false, 404, MSG_ACCT_NOT_FOUND, currBal, currBal, null);
        }

        String nextTranId = nextTransactionId();
        String nowTs = LocalDateTime.now().format(COBOL_TS_FMT);

        Transaction payment = new Transaction(
                nextTranId,
                "02",
                2,
                "POS TERM",
                "BILL PAYMENT - ONLINE",
                currBal,
                999999999L,
                "BILL PAYMENT",
                "N/A",
                "N/A",
                xrefs.get(0).getCardNum(),
                nowTs,
                nowTs);

        entityManager.persist(payment);
        BigDecimal newBal = currBal.subtract(currBal);
        account.setCurrBal(newBal);
        accountRepository.save(account);
        entityManager.flush();

        return new BillPayResult(
                true,
                200,
                "Payment successful.  Your Transaction ID is " + nextTranId + ".",
                currBal,
                newBal,
                payment);
    }

    private String nextTransactionId() {
        entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(:key)")
                .setParameter("key", TRAN_ID_ADVISORY_LOCK_KEY)
                .getSingleResult();
        long maxId = transactionRepository.findTopByOrderByTranIdDesc()
                .map(Transaction::getTranId)
                .filter(id -> id.chars().allMatch(Character::isDigit))
                .map(Long::parseLong)
                .orElse(0L);
        return String.format(Locale.ROOT, "%016d", maxId + 1);
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
