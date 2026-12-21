package com.carddemo.account;

import com.carddemo.domain.Account;
import com.carddemo.domain.CardXref;
import com.carddemo.domain.Customer;
import com.carddemo.repository.AccountRepository;
import com.carddemo.repository.CardXrefRepository;
import com.carddemo.repository.CustomerRepository;
import com.carddemo.util.CardDemoDateEdits;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Java equivalent of {@code app/cbl/COACTVWC.cbl} (CAVW) and
 * {@code app/cbl/COACTUPC.cbl} (CAUP — atomic Account + Customer update).
 */
@Service
public class AccountCustomerService {

    public static final String MSG_INVALID_ACCT_ID = "Account number must be a non zero 11 digit number";
    public static final String MSG_ACCT_NOT_FOUND = "Did not find this account in account master file";
    public static final String MSG_CUST_NOT_FOUND = "Did not find associated customer in master file";
    public static final String MSG_INVALID_STATUS = "Account Status must be Y or N";
    public static final String MSG_INVALID_FICO = "FICO Score should be between 300 and 850";
    public static final String MSG_INVALID_SSN = "SSN must be a valid 9 digit number";
    public static final String MSG_INVALID_PRI_HOLDER = "Primary Card Holder indicator must be Y or N";
    public static final String MSG_CHANGES_COMMITTED = "Changes committed to database";

    public record AccountCustomerView(
            Account account,
            Customer customer,
            List<String> cardNumbers) {
    }

    public record AccountCustomerUpdateRequest(
            String activeStatus,
            BigDecimal currBal,
            BigDecimal creditLimit,
            BigDecimal cashCreditLimit,
            String openDate,
            String expirationDate,
            String reissueDate,
            BigDecimal currCycCredit,
            BigDecimal currCycDebit,
            String groupId,
            String firstName,
            String middleName,
            String lastName,
            String addrLine1,
            String addrLine2,
            String addrLine3,
            String addrStateCd,
            String addrCountryCd,
            String addrZip,
            String phoneNum1,
            String phoneNum2,
            String ssn,
            String govtIssuedId,
            String dobYyyyMmDd,
            String eftAccountId,
            String priCardHolderInd,
            Integer ficoCreditScore) {
    }

    public record UpdateResult(
            boolean success,
            int httpStatus,
            String message,
            AccountCustomerView view) {

        public static UpdateResult ok(AccountCustomerView view) {
            return new UpdateResult(true, 200, MSG_CHANGES_COMMITTED, view);
        }

        public static UpdateResult error(int status, String message) {
            return new UpdateResult(false, status, message, null);
        }
    }

    private final AccountRepository accountRepository;
    private final CustomerRepository customerRepository;
    private final CardXrefRepository cardXrefRepository;

    public AccountCustomerService(
            AccountRepository accountRepository,
            CustomerRepository customerRepository,
            CardXrefRepository cardXrefRepository) {
        this.accountRepository = accountRepository;
        this.customerRepository = customerRepository;
        this.cardXrefRepository = cardXrefRepository;
    }

    @Transactional(readOnly = true)
    public Optional<AccountCustomerView> getAccountAndCustomer(Long acctId) {
        if (acctId == null || acctId <= 0) {
            return Optional.empty();
        }
        Optional<Account> accountOpt = accountRepository.findById(acctId);
        if (accountOpt.isEmpty()) {
            return Optional.empty();
        }
        List<CardXref> xrefs = cardXrefRepository.findByAcctId(acctId);
        Customer customer = xrefs.isEmpty()
                ? null
                : customerRepository.findById(xrefs.get(0).getCustId()).orElse(null);
        List<String> cardNums = xrefs.stream().map(CardXref::getCardNum).toList();
        return Optional.of(new AccountCustomerView(accountOpt.get(), customer, cardNums));
    }

    @Transactional
    public UpdateResult updateAccountAndCustomer(Long acctId, AccountCustomerUpdateRequest req, LocalDate today) {
        if (acctId == null || acctId <= 0) {
            return UpdateResult.error(400, MSG_INVALID_ACCT_ID);
        }
        Optional<Account> accountOpt = accountRepository.findByIdForUpdate(acctId);
        if (accountOpt.isEmpty()) {
            return UpdateResult.error(404, MSG_ACCT_NOT_FOUND);
        }
        List<CardXref> xrefs = cardXrefRepository.findByAcctId(acctId);
        if (xrefs.isEmpty()) {
            return UpdateResult.error(404, MSG_CUST_NOT_FOUND);
        }
        Optional<Customer> customerOpt = customerRepository.findByIdForUpdate(xrefs.get(0).getCustId());
        if (customerOpt.isEmpty()) {
            return UpdateResult.error(404, MSG_CUST_NOT_FOUND);
        }

        String validationError = validateUpdate(req, today);
        if (validationError != null) {
            return UpdateResult.error(400, validationError);
        }

        Account account = accountOpt.get();
        Customer customer = customerOpt.get();

        if (req.activeStatus() != null) {
            account.setActiveStatus(req.activeStatus().trim().toUpperCase(Locale.ROOT));
        }
        if (req.currBal() != null) {
            account.setCurrBal(req.currBal());
        }
        if (req.creditLimit() != null) {
            account.setCreditLimit(req.creditLimit());
        }
        if (req.cashCreditLimit() != null) {
            account.setCashCreditLimit(req.cashCreditLimit());
        }
        if (req.openDate() != null) {
            account.setOpenDate(req.openDate().trim());
        }
        if (req.expirationDate() != null) {
            account.setExpirationDate(req.expirationDate().trim());
        }
        if (req.reissueDate() != null) {
            account.setReissueDate(req.reissueDate().trim());
        }
        if (req.currCycCredit() != null) {
            account.setCurrCycCredit(req.currCycCredit());
        }
        if (req.currCycDebit() != null) {
            account.setCurrCycDebit(req.currCycDebit());
        }
        if (req.groupId() != null) {
            account.setGroupId(req.groupId().trim());
        }
        if (req.addrZip() != null) {
            account.setAddrZip(req.addrZip().trim());
            customer.setAddrZip(req.addrZip().trim());
        }

        if (req.firstName() != null) {
            customer.setFirstName(req.firstName().trim());
        }
        if (req.middleName() != null) {
            customer.setMiddleName(req.middleName().trim());
        }
        if (req.lastName() != null) {
            customer.setLastName(req.lastName().trim());
        }
        if (req.addrLine1() != null) {
            customer.setAddrLine1(req.addrLine1().trim());
        }
        if (req.addrLine2() != null) {
            customer.setAddrLine2(req.addrLine2().trim());
        }
        if (req.addrLine3() != null) {
            customer.setAddrLine3(req.addrLine3().trim());
        }
        if (req.addrStateCd() != null) {
            customer.setAddrStateCd(req.addrStateCd().trim().toUpperCase(Locale.ROOT));
        }
        if (req.addrCountryCd() != null) {
            customer.setAddrCountryCd(req.addrCountryCd().trim().toUpperCase(Locale.ROOT));
        }
        if (req.phoneNum1() != null) {
            customer.setPhoneNum1(req.phoneNum1().trim());
        }
        if (req.phoneNum2() != null) {
            customer.setPhoneNum2(req.phoneNum2().trim());
        }
        if (req.ssn() != null) {
            customer.setSsn(req.ssn().trim());
        }
        if (req.govtIssuedId() != null) {
            customer.setGovtIssuedId(req.govtIssuedId().trim());
        }
        if (req.dobYyyyMmDd() != null) {
            customer.setDobYyyyMmDd(req.dobYyyyMmDd().trim());
        }
        if (req.eftAccountId() != null) {
            customer.setEftAccountId(req.eftAccountId().trim());
        }
        if (req.priCardHolderInd() != null) {
            customer.setPriCardHolderInd(req.priCardHolderInd().trim().toUpperCase(Locale.ROOT));
        }
        if (req.ficoCreditScore() != null) {
            customer.setFicoCreditScore(req.ficoCreditScore());
        }

        Account savedAccount = accountRepository.save(account);
        Customer savedCustomer = customerRepository.save(customer);
        List<String> cardNums = xrefs.stream().map(CardXref::getCardNum).toList();
        return UpdateResult.ok(new AccountCustomerView(savedAccount, savedCustomer, cardNums));
    }

    private String validateUpdate(AccountCustomerUpdateRequest req, LocalDate today) {
        if (req == null) {
            return "Update payload is required";
        }
        if (req.activeStatus() != null) {
            String s = req.activeStatus().trim().toUpperCase(Locale.ROOT);
            if (!"Y".equals(s) && !"N".equals(s)) {
                return MSG_INVALID_STATUS;
            }
        }
        if (req.openDate() != null) {
            String err = validateIsoDate("Open Date", req.openDate());
            if (err != null) {
                return err;
            }
        }
        if (req.expirationDate() != null) {
            String err = validateIsoDate("Expiry Date", req.expirationDate());
            if (err != null) {
                return err;
            }
        }
        if (req.reissueDate() != null) {
            String err = validateIsoDate("Reissue Date", req.reissueDate());
            if (err != null) {
                return err;
            }
        }
        if (req.dobYyyyMmDd() != null) {
            CardDemoDateEdits.EditResult dobEdit = parseAndEditIsoDate("Date of Birth", req.dobYyyyMmDd());
            if (!dobEdit.valid()) {
                return dobEdit.errorMessage();
            }
            CardDemoDateEdits.EditResult pastCheck =
                    CardDemoDateEdits.editDateOfBirth("Date of Birth", dobEdit.parsedDate(), today);
            if (!pastCheck.valid()) {
                return pastCheck.errorMessage();
            }
        }
        if (req.ficoCreditScore() != null
                && (req.ficoCreditScore() < 300 || req.ficoCreditScore() > 850)) {
            return MSG_INVALID_FICO;
        }
        if (req.ssn() != null) {
            String ssn = req.ssn().trim();
            if (ssn.length() != 9 || !isAllDigits(ssn)) {
                return MSG_INVALID_SSN;
            }
            int area = Integer.parseInt(ssn.substring(0, 3));
            if (area == 0 || area == 666 || area >= 900) {
                return MSG_INVALID_SSN;
            }
        }
        if (req.priCardHolderInd() != null) {
            String ind = req.priCardHolderInd().trim().toUpperCase(Locale.ROOT);
            if (!"Y".equals(ind) && !"N".equals(ind)) {
                return MSG_INVALID_PRI_HOLDER;
            }
        }
        if (req.firstName() != null && req.firstName().trim().isEmpty()) {
            return "First Name must not be blank.";
        }
        if (req.lastName() != null && req.lastName().trim().isEmpty()) {
            return "Last Name must not be blank.";
        }
        if (req.addrLine1() != null && req.addrLine1().trim().isEmpty()) {
            return "Address Line 1 must not be blank.";
        }
        if (req.addrZip() != null && req.addrZip().trim().isEmpty()) {
            return "ZIP Code must not be blank.";
        }
        return null;
    }

    private String validateIsoDate(String fieldName, String isoDate) {
        CardDemoDateEdits.EditResult edit = parseAndEditIsoDate(fieldName, isoDate);
        return edit.valid() ? null : edit.errorMessage();
    }

    private CardDemoDateEdits.EditResult parseAndEditIsoDate(String fieldName, String isoDate) {
        String s = isoDate == null ? "" : isoDate.trim();
        String[] parts = s.split("-", -1);
        if (s.length() != 10 || parts.length != 3
                || parts[0].length() != 4 || parts[1].length() != 2 || parts[2].length() != 2) {
            return CardDemoDateEdits.EditResult.error(fieldName + " must be in YYYY-MM-DD format.");
        }
        return CardDemoDateEdits.editDateCcyymmdd(fieldName, parts[0], parts[1], parts[2]);
    }

    private static boolean isAllDigits(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return !s.isEmpty();
    }
}
