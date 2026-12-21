package com.carddemo.report;

import com.carddemo.domain.CardXref;
import com.carddemo.domain.Transaction;
import com.carddemo.domain.TransactionCategory;
import com.carddemo.domain.TransactionCategoryId;
import com.carddemo.domain.TransactionType;
import com.carddemo.repository.CardXrefRepository;
import com.carddemo.repository.TransactionCategoryRepository;
import com.carddemo.repository.TransactionRepository;
import com.carddemo.repository.TransactionTypeRepository;
import com.carddemo.util.CeedaysDateValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Java equivalent of {@code app/cbl/CBTRN03C.cbl} (batch transaction report)
 * and {@code app/cbl/CORPT00C.cbl} (CICS {@code CR00} report trigger).
 */
@Service
public class TransactionReportService {

    public static final String MSG_SELECT_REPORT_TYPE = "Select a report type to print report...";
    public static final String MSG_CONFIRM_PRINT = "Please confirm to print the report...";
    public static final String MSG_INVALID_START_DATE = "Start Date - Not a valid date...";
    public static final String MSG_INVALID_END_DATE = "End Date - Not a valid date...";
    public static final String MSG_END_BEFORE_START = "End Date cannot be earlier than Start Date...";

    public enum ReportType {
        MONTHLY, YEARLY, CUSTOM
    }

    public record ReportRequest(
            ReportType reportType,
            String startDate,
            String endDate,
            boolean confirm) {
    }

    public record ReportTransactionLine(
            String tranId,
            Long acctId,
            String cardNum,
            String typeCd,
            String typeDesc,
            Integer catCd,
            String catDesc,
            String source,
            BigDecimal amount,
            String procDate) {
    }

    public record AccountReportGroup(
            Long acctId,
            String cardNum,
            List<ReportTransactionLine> transactions,
            BigDecimal accountTotal) {
    }

    public record TransactionReportResult(
            boolean generated,
            int httpStatus,
            String message,
            String startDate,
            String endDate,
            List<AccountReportGroup> accountGroups,
            BigDecimal grandTotal,
            List<String> renderedLines) {
    }

    private final TransactionRepository transactionRepository;
    private final CardXrefRepository cardXrefRepository;
    private final TransactionTypeRepository transactionTypeRepository;
    private final TransactionCategoryRepository transactionCategoryRepository;

    public TransactionReportService(
            TransactionRepository transactionRepository,
            CardXrefRepository cardXrefRepository,
            TransactionTypeRepository transactionTypeRepository,
            TransactionCategoryRepository transactionCategoryRepository) {
        this.transactionRepository = transactionRepository;
        this.cardXrefRepository = cardXrefRepository;
        this.transactionTypeRepository = transactionTypeRepository;
        this.transactionCategoryRepository = transactionCategoryRepository;
    }

    @Transactional(readOnly = true)
    public TransactionReportResult requestReport(ReportRequest req, LocalDate today) {
        if (req == null || req.reportType() == null) {
            return new TransactionReportResult(
                    false, 400, MSG_SELECT_REPORT_TYPE, null, null, List.of(), BigDecimal.ZERO, List.of());
        }

        String resolvedStart;
        String resolvedEnd;
        switch (req.reportType()) {
            case MONTHLY -> {
                YearMonth ym = YearMonth.from(today);
                resolvedStart = ym.atDay(1).toString();
                resolvedEnd = ym.atEndOfMonth().toString();
            }
            case YEARLY -> {
                resolvedStart = LocalDate.of(today.getYear(), 1, 1).toString();
                resolvedEnd = LocalDate.of(today.getYear(), 12, 31).toString();
            }
            case CUSTOM -> {
                String trimmedStart = req.startDate() == null ? null : req.startDate().trim();
                String trimmedEnd = req.endDate() == null ? null : req.endDate().trim();
                if (trimmedStart == null || !CeedaysDateValidator.validate(trimmedStart, "YYYY-MM-DD").isValid()) {
                    return new TransactionReportResult(
                            false, 400, MSG_INVALID_START_DATE, null, null, List.of(), BigDecimal.ZERO, List.of());
                }
                if (trimmedEnd == null || !CeedaysDateValidator.validate(trimmedEnd, "YYYY-MM-DD").isValid()) {
                    return new TransactionReportResult(
                            false, 400, MSG_INVALID_END_DATE, null, null, List.of(), BigDecimal.ZERO, List.of());
                }
                if (trimmedEnd.compareTo(trimmedStart) < 0) {
                    return new TransactionReportResult(
                            false, 400, MSG_END_BEFORE_START, null, null, List.of(), BigDecimal.ZERO, List.of());
                }
                resolvedStart = trimmedStart;
                resolvedEnd = trimmedEnd;
            }
            default -> throw new IllegalStateException("Unexpected report type: " + req.reportType());
        }

        if (!req.confirm()) {
            return new TransactionReportResult(
                    false, 200, MSG_CONFIRM_PRINT, resolvedStart, resolvedEnd, List.of(), BigDecimal.ZERO, List.of());
        }

        return generateReport(resolvedStart, resolvedEnd);
    }

    @Transactional(readOnly = true)
    public TransactionReportResult generateReport(String startDate, String endDate) {
        Map<String, CardXref> xrefByCard = cardXrefRepository.findAll().stream()
                .collect(Collectors.toMap(CardXref::getCardNum, x -> x, (a, b) -> a));
        Map<String, String> typeDescByCode = transactionTypeRepository.findAll().stream()
                .collect(Collectors.toMap(TransactionType::getTypeCd, TransactionType::getTypeDesc, (a, b) -> a));
        Map<TransactionCategoryId, String> catDescById = transactionCategoryRepository.findAll().stream()
                .collect(Collectors.toMap(TransactionCategory::getId, TransactionCategory::getCatDesc, (a, b) -> a));

        String cleanStart = startDate.trim();
        String cleanEnd = endDate.trim();
        List<Transaction> matching = transactionRepository.findAll().stream()
                .filter(tx -> {
                    String procDate = extractDate(tx);
                    return procDate.compareTo(cleanStart) >= 0 && procDate.compareTo(cleanEnd) <= 0;
                })
                .sorted(Comparator.comparing((Transaction tx) -> {
                    CardXref x = xrefByCard.get(tx.getCardNum());
                    return x != null ? x.getAcctId() : 0L;
                }).thenComparing(Transaction::getCardNum).thenComparing(Transaction::getTranId))
                .toList();

        Map<Long, List<ReportTransactionLine>> byAccount = new LinkedHashMap<>();
        for (Transaction tx : matching) {
            CardXref xref = xrefByCard.get(tx.getCardNum());
            Long acctId = xref != null ? xref.getAcctId() : 0L;
            String typeDesc = typeDescByCode.getOrDefault(tx.getTypeCd(), "");
            String catDesc = catDescById.getOrDefault(
                    new TransactionCategoryId(tx.getTypeCd(), tx.getCatCd()), "");
            String procDate = extractDate(tx);

            byAccount.computeIfAbsent(acctId, k -> new ArrayList<>())
                    .add(new ReportTransactionLine(
                            tx.getTranId(), acctId, tx.getCardNum(), tx.getTypeCd(), typeDesc,
                            tx.getCatCd(), catDesc, tx.getSource(), tx.getAmount(), procDate));
        }

        List<AccountReportGroup> groups = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        lines.add(String.format("DALYREPT  TRANSACTION DETAIL REPORT   %s TO %s", cleanStart, cleanEnd));
        BigDecimal grandTotal = BigDecimal.ZERO;

        for (Map.Entry<Long, List<ReportTransactionLine>> entry : byAccount.entrySet()) {
            Long acctId = entry.getKey();
            List<ReportTransactionLine> txLines = entry.getValue();
            BigDecimal acctTotal = txLines.stream()
                    .map(ReportTransactionLine::amount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            grandTotal = grandTotal.add(acctTotal);
            groups.add(new AccountReportGroup(acctId, txLines.get(0).cardNum(), txLines, acctTotal));

            for (ReportTransactionLine l : txLines) {
                lines.add(String.format("%-16s %011d %-2s %-15s %04d %-20s %-10s %12.2f",
                        l.tranId(), l.acctId(), l.typeCd(), l.typeDesc(), l.catCd(), l.catDesc(),
                        l.source(), l.amount()));
            }
            lines.add(String.format("Account Total (%011d): %12.2f", acctId, acctTotal));
        }
        lines.add(String.format("Grand Total: %12.2f", grandTotal));

        return new TransactionReportResult(
                true, 200, "Report submitted for printing...", startDate, endDate, groups, grandTotal, lines);
    }

    private static String extractDate(Transaction tx) {
        if (tx.getProcTs() != null && tx.getProcTs().trim().length() >= 10) {
            return tx.getProcTs().trim().substring(0, 10);
        }
        if (tx.getOrigTs() != null && tx.getOrigTs().trim().length() >= 10) {
            return tx.getOrigTs().trim().substring(0, 10);
        }
        return "";
    }
}
