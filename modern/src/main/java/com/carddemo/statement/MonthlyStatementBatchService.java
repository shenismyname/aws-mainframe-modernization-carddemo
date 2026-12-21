package com.carddemo.statement;

import com.carddemo.domain.Account;
import com.carddemo.domain.CardXref;
import com.carddemo.domain.Customer;
import com.carddemo.domain.Transaction;
import com.carddemo.repository.AccountRepository;
import com.carddemo.repository.CardXrefRepository;
import com.carddemo.repository.CustomerRepository;
import com.carddemo.repository.TransactionRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Java equivalent of {@code app/cbl/CBSTM03A.CBL} and {@code CBSTM03B.CBL}
 * ({@code CREASTMT}): generates monthly cardholder statements in both
 * plain-text and HTML formats.
 */
@Service
public class MonthlyStatementBatchService {

    public record CardStatement(
            String cardNum,
            Long acctId,
            Long custId,
            String customerName,
            BigDecimal currentBalance,
            Integer ficoScore,
            int transactionCount,
            BigDecimal totalExpenditure,
            String plainText,
            String html) {
    }

    public record StatementBatchResult(
            int statementCount,
            List<CardStatement> statements,
            String combinedPlainText,
            String combinedHtml) {
    }

    private final CardXrefRepository cardXrefRepository;
    private final AccountRepository accountRepository;
    private final CustomerRepository customerRepository;
    private final TransactionRepository transactionRepository;

    public MonthlyStatementBatchService(
            CardXrefRepository cardXrefRepository,
            AccountRepository accountRepository,
            CustomerRepository customerRepository,
            TransactionRepository transactionRepository) {
        this.cardXrefRepository = cardXrefRepository;
        this.accountRepository = accountRepository;
        this.customerRepository = customerRepository;
        this.transactionRepository = transactionRepository;
    }

    @Transactional(readOnly = true)
    public StatementBatchResult generateStatements() {
        List<CardXref> xrefs = cardXrefRepository.findAll(Sort.by(Sort.Direction.ASC, "cardNum"));
        Map<Long, Account> accountsById = accountRepository.findAll().stream()
                .collect(Collectors.toMap(Account::getAcctId, a -> a));
        Map<Long, Customer> customersById = customerRepository.findAll().stream()
                .collect(Collectors.toMap(Customer::getCustId, c -> c));
        Map<String, List<Transaction>> txByCard = transactionRepository.findAll().stream()
                .sorted(Comparator.comparing(Transaction::getCardNum).thenComparing(Transaction::getTranId))
                .collect(Collectors.groupingBy(Transaction::getCardNum, LinkedHashMap::new, Collectors.toList()));

        List<CardStatement> statements = new ArrayList<>();
        StringBuilder allText = new StringBuilder();
        StringBuilder allHtml = new StringBuilder();
        allHtml.append("<!DOCTYPE html><html><head><title>CardDemo Monthly Statements</title></head><body>\n");

        for (CardXref xref : xrefs) {
            Account acct = accountsById.get(xref.getAcctId());
            Customer cust = customersById.get(xref.getCustId());
            if (acct == null || cust == null) {
                continue;
            }
            List<Transaction> txs = txByCard.getOrDefault(xref.getCardNum(), List.of());
            BigDecimal totalExp = txs.stream()
                    .map(Transaction::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            String fullName = (cust.getFirstName().trim() + " "
                    + (cust.getMiddleName() != null ? cust.getMiddleName().trim() + " " : "")
                    + cust.getLastName().trim()).replaceAll("\\s+", " ").trim();

            String plain = renderPlainText(xref.getCardNum(), acct, cust, fullName, txs, totalExp);
            String html = renderHtml(xref.getCardNum(), acct, cust, fullName, txs, totalExp);

            statements.add(new CardStatement(
                    xref.getCardNum(),
                    acct.getAcctId(),
                    cust.getCustId(),
                    fullName,
                    acct.getCurrBal(),
                    cust.getFicoCreditScore(),
                    txs.size(),
                    totalExp,
                    plain,
                    html));
            allText.append(plain).append('\n');
            allHtml.append(html).append('\n');
        }

        allHtml.append("</body></html>\n");
        return new StatementBatchResult(statements.size(), statements, allText.toString(), allHtml.toString());
    }

    private static String renderPlainText(
            String cardNum,
            Account acct,
            Customer cust,
            String fullName,
            List<Transaction> txs,
            BigDecimal totalExp) {
        StringBuilder sb = new StringBuilder();
        sb.append("********************************************************************************\n");
        sb.append(String.format("Bank of CardDemo - Statement for Card: %s%n", cardNum));
        sb.append(String.format("%s%n", fullName));
        String addrLine2 = cust.getAddrLine2() == null ? "" : cust.getAddrLine2().trim();
        String addrCountry = cust.getAddrCountryCd() == null ? "" : cust.getAddrCountryCd().trim();
        sb.append(String.format("%s%s %s %s %s%s%n",
                cust.getAddrLine1().trim(),
                addrLine2.isEmpty() ? "" : " " + addrLine2,
                cust.getAddrLine3().trim(),
                cust.getAddrStateCd().trim(),
                cust.getAddrZip().trim(),
                addrCountry.isEmpty() ? "" : " " + addrCountry));
        sb.append("--------------------------------- Basic Details --------------------------------\n");
        sb.append(String.format("Account ID         : %011d%n", acct.getAcctId()));
        sb.append(String.format("Current Balance    : %12.2f%n", acct.getCurrBal()));
        sb.append(String.format("FICO Score         : %d%n", cust.getFicoCreditScore()));
        sb.append("------------------------------ TRANSACTION SUMMARY -----------------------------\n");
        for (Transaction tx : txs) {
            sb.append(String.format("%-16.16s %-45.45s %12.2f%n",
                    tx.getTranId(), tx.getDescription().trim(), tx.getAmount()));
        }
        sb.append(String.format("Total EXP: %12.2f%n", totalExp));
        sb.append("********************************* END OF STATEMENT *****************************\n");
        return sb.toString();
    }

    private static String renderHtml(
            String cardNum,
            Account acct,
            Customer cust,
            String fullName,
            List<Transaction> txs,
            BigDecimal totalExp) {
        StringBuilder sb = new StringBuilder();
        sb.append("<section class=\"statement\" data-account=\"").append(acct.getAcctId()).append("\">\n");
        sb.append("<h2>Bank of CardDemo - Statement (Card ").append(escapeHtml(cardNum)).append(")</h2>\n");
        String addrLine2 = cust.getAddrLine2() == null ? "" : cust.getAddrLine2().trim();
        String addrCountry = cust.getAddrCountryCd() == null ? "" : cust.getAddrCountryCd().trim();
        sb.append("<p>").append(escapeHtml(fullName)).append("<br/>")
                .append(escapeHtml(cust.getAddrLine1().trim()))
                .append(addrLine2.isEmpty() ? "" : ", " + escapeHtml(addrLine2))
                .append(", ")
                .append(escapeHtml(cust.getAddrLine3().trim())).append(" ")
                .append(escapeHtml(cust.getAddrStateCd().trim())).append(" ")
                .append(escapeHtml(cust.getAddrZip().trim()))
                .append(addrCountry.isEmpty() ? "" : " " + escapeHtml(addrCountry))
                .append("</p>\n");
        sb.append("<table><tr><th>Account ID</th><td>").append(String.format("%011d", acct.getAcctId()))
                .append("</td><th>Current Balance</th><td>").append(String.format("%.2f", acct.getCurrBal()))
                .append("</td><th>FICO</th><td>").append(cust.getFicoCreditScore())
                .append("</td></tr></table>\n");
        sb.append("<table><thead><tr><th>Transaction ID</th><th>Description</th><th>Amount</th></tr></thead><tbody>\n");
        for (Transaction tx : txs) {
            sb.append("<tr><td>").append(escapeHtml(tx.getTranId())).append("</td><td>")
                    .append(escapeHtml(tx.getDescription().trim())).append("</td><td>")
                    .append(String.format("%.2f", tx.getAmount())).append("</td></tr>\n");
        }
        sb.append("</tbody><tfoot><tr><td colspan=\"2\">Total EXP</td><td>")
                .append(String.format("%.2f", totalExp)).append("</td></tr></tfoot></table>\n");
        sb.append("</section>\n");
        return sb.toString();
    }

    private static String escapeHtml(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
