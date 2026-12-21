package com.carddemo.copybook;

import static com.carddemo.copybook.FixedWidthLine.normalize;
import static com.carddemo.copybook.FixedWidthLine.padRight;
import static com.carddemo.copybook.FixedWidthLine.padZeroInt;
import static com.carddemo.copybook.FixedWidthLine.padZeroLong;
import static com.carddemo.copybook.FixedWidthLine.sliceInt;
import static com.carddemo.copybook.FixedWidthLine.sliceLong;
import static com.carddemo.copybook.FixedWidthLine.sliceTrimRight;

import com.carddemo.domain.Account;
import com.carddemo.domain.Card;
import com.carddemo.domain.CardXref;
import com.carddemo.domain.Customer;
import com.carddemo.domain.DisclosureGroup;
import com.carddemo.domain.DisclosureGroupId;
import com.carddemo.domain.Transaction;
import com.carddemo.domain.TransactionCategory;
import com.carddemo.domain.TransactionCategoryBalance;
import com.carddemo.domain.TransactionCategoryBalanceId;
import com.carddemo.domain.TransactionCategoryId;
import com.carddemo.domain.TransactionType;
import com.carddemo.domain.UserSecurity;

/**
 * Fixed-width codecs matching the 10 core CardDemo COBOL copybooks:
 * CSUSR01Y, CVCUS01Y, CVACT01Y, CVACT02Y, CVACT03Y, CVTRA01Y..CVTRA06Y.
 */
public final class CoreCopybookCodecs {

    private CoreCopybookCodecs() {
    }

    /** CSUSR01Y (80 bytes, 57 data + 23 filler). */
    public static final CopybookCodec<UserSecurity> USER_SECURITY = new CopybookCodec<>() {
        @Override
        public int recordLength() {
            return 80;
        }

        @Override
        public int dataLength() {
            return 57;
        }

        @Override
        public UserSecurity parse(String record) {
            String line = normalize(record, recordLength());
            return new UserSecurity(
                    sliceTrimRight(line, 0, 8),
                    sliceTrimRight(line, 8, 20),
                    sliceTrimRight(line, 28, 20),
                    sliceTrimRight(line, 48, 8),
                    sliceTrimRight(line, 56, 1)
            );
        }

        @Override
        public String format(UserSecurity u) {
            return padRight(u.getUserId(), 8)
                    + padRight(u.getFirstName(), 20)
                    + padRight(u.getLastName(), 20)
                    + padRight(u.getPassword(), 8)
                    + padRight(u.getUserType(), 1)
                    + " ".repeat(23);
        }
    };

    /** CVCUS01Y (500 bytes, 332 data + 168 filler). */
    public static final CopybookCodec<Customer> CUSTOMER = new CopybookCodec<>() {
        @Override
        public int recordLength() {
            return 500;
        }

        @Override
        public int dataLength() {
            return 332;
        }

        @Override
        public Customer parse(String record) {
            String line = normalize(record, recordLength());
            return new Customer(
                    sliceLong(line, 0, 9),
                    sliceTrimRight(line, 9, 25),
                    sliceTrimRight(line, 34, 25),
                    sliceTrimRight(line, 59, 25),
                    sliceTrimRight(line, 84, 50),
                    sliceTrimRight(line, 134, 50),
                    sliceTrimRight(line, 184, 50),
                    sliceTrimRight(line, 234, 2),
                    sliceTrimRight(line, 236, 3),
                    sliceTrimRight(line, 239, 10),
                    sliceTrimRight(line, 249, 15),
                    sliceTrimRight(line, 264, 15),
                    line.substring(279, 288),
                    sliceTrimRight(line, 288, 20),
                    sliceTrimRight(line, 308, 10),
                    sliceTrimRight(line, 318, 10),
                    sliceTrimRight(line, 328, 1),
                    sliceInt(line, 329, 3)
            );
        }

        @Override
        public String format(Customer c) {
            return padZeroLong(c.getCustId(), 9)
                    + padRight(c.getFirstName(), 25)
                    + padRight(c.getMiddleName(), 25)
                    + padRight(c.getLastName(), 25)
                    + padRight(c.getAddrLine1(), 50)
                    + padRight(c.getAddrLine2(), 50)
                    + padRight(c.getAddrLine3(), 50)
                    + padRight(c.getAddrStateCd(), 2)
                    + padRight(c.getAddrCountryCd(), 3)
                    + padRight(c.getAddrZip(), 10)
                    + padRight(c.getPhoneNum1(), 15)
                    + padRight(c.getPhoneNum2(), 15)
                    + padRight(c.getSsn(), 9)
                    + padRight(c.getGovtIssuedId(), 20)
                    + padRight(c.getDobYyyyMmDd(), 10)
                    + padRight(c.getEftAccountId(), 10)
                    + padRight(c.getPriCardHolderInd(), 1)
                    + padZeroInt(c.getFicoCreditScore(), 3)
                    + " ".repeat(168);
        }
    };

    /** CVACT01Y (300 bytes, 122 data + 178 filler). */
    public static final CopybookCodec<Account> ACCOUNT = new CopybookCodec<>() {
        @Override
        public int recordLength() {
            return 300;
        }

        @Override
        public int dataLength() {
            return 122;
        }

        @Override
        public Account parse(String record) {
            String line = normalize(record, recordLength());
            return new Account(
                    sliceLong(line, 0, 11),
                    sliceTrimRight(line, 11, 1),
                    ZonedDecimal.parse(line.substring(12, 24), 2),
                    ZonedDecimal.parse(line.substring(24, 36), 2),
                    ZonedDecimal.parse(line.substring(36, 48), 2),
                    sliceTrimRight(line, 48, 10),
                    sliceTrimRight(line, 58, 10),
                    sliceTrimRight(line, 68, 10),
                    ZonedDecimal.parse(line.substring(78, 90), 2),
                    ZonedDecimal.parse(line.substring(90, 102), 2),
                    sliceTrimRight(line, 102, 10),
                    sliceTrimRight(line, 112, 10)
            );
        }

        @Override
        public String format(Account a) {
            return padZeroLong(a.getAcctId(), 11)
                    + padRight(a.getActiveStatus(), 1)
                    + ZonedDecimal.format(a.getCurrBal(), 12, 2)
                    + ZonedDecimal.format(a.getCreditLimit(), 12, 2)
                    + ZonedDecimal.format(a.getCashCreditLimit(), 12, 2)
                    + padRight(a.getOpenDate(), 10)
                    + padRight(a.getExpirationDate(), 10)
                    + padRight(a.getReissueDate(), 10)
                    + ZonedDecimal.format(a.getCurrCycCredit(), 12, 2)
                    + ZonedDecimal.format(a.getCurrCycDebit(), 12, 2)
                    + padRight(a.getAddrZip(), 10)
                    + padRight(a.getGroupId(), 10)
                    + " ".repeat(178);
        }
    };

    /** CVACT02Y (150 bytes, 91 data + 59 filler). */
    public static final CopybookCodec<Card> CARD = new CopybookCodec<>() {
        @Override
        public int recordLength() {
            return 150;
        }

        @Override
        public int dataLength() {
            return 91;
        }

        @Override
        public Card parse(String record) {
            String line = normalize(record, recordLength());
            return new Card(
                    sliceTrimRight(line, 0, 16),
                    sliceLong(line, 16, 11),
                    sliceInt(line, 27, 3),
                    sliceTrimRight(line, 30, 50),
                    sliceTrimRight(line, 80, 10),
                    sliceTrimRight(line, 90, 1)
            );
        }

        @Override
        public String format(Card c) {
            return padRight(c.getCardNum(), 16)
                    + padZeroLong(c.getAcctId(), 11)
                    + padZeroInt(c.getCvvCd(), 3)
                    + padRight(c.getEmbossedName(), 50)
                    + padRight(c.getExpirationDate(), 10)
                    + padRight(c.getActiveStatus(), 1)
                    + " ".repeat(59);
        }
    };

    /** CVACT03Y (50 bytes, 36 data + 14 filler). */
    public static final CopybookCodec<CardXref> CARD_XREF = new CopybookCodec<>() {
        @Override
        public int recordLength() {
            return 50;
        }

        @Override
        public int dataLength() {
            return 36;
        }

        @Override
        public CardXref parse(String record) {
            String line = normalize(record, recordLength());
            return new CardXref(
                    sliceTrimRight(line, 0, 16),
                    sliceLong(line, 16, 9),
                    sliceLong(line, 25, 11)
            );
        }

        @Override
        public String format(CardXref x) {
            return padRight(x.getCardNum(), 16)
                    + padZeroLong(x.getCustId(), 9)
                    + padZeroLong(x.getAcctId(), 11)
                    + " ".repeat(14);
        }
    };

    /** CVTRA01Y (50 bytes, 28 data + 22 filler). */
    public static final CopybookCodec<TransactionCategoryBalance> TRANSACTION_CATEGORY_BALANCE = new CopybookCodec<>() {
        @Override
        public int recordLength() {
            return 50;
        }

        @Override
        public int dataLength() {
            return 28;
        }

        @Override
        public TransactionCategoryBalance parse(String record) {
            String line = normalize(record, recordLength());
            return new TransactionCategoryBalance(
                    new TransactionCategoryBalanceId(
                            sliceLong(line, 0, 11),
                            sliceTrimRight(line, 11, 2),
                            sliceInt(line, 13, 4)
                    ),
                    ZonedDecimal.parse(line.substring(17, 28), 2)
            );
        }

        @Override
        public String format(TransactionCategoryBalance b) {
            return padZeroLong(b.getId().getAcctId(), 11)
                    + padRight(b.getId().getTypeCd(), 2)
                    + padZeroInt(b.getId().getCatCd(), 4)
                    + ZonedDecimal.format(b.getBalance(), 11, 2)
                    + " ".repeat(22);
        }
    };

    /** CVTRA02Y (50 bytes, 22 data + 28 filler). */
    public static final CopybookCodec<DisclosureGroup> DISCLOSURE_GROUP = new CopybookCodec<>() {
        @Override
        public int recordLength() {
            return 50;
        }

        @Override
        public int dataLength() {
            return 22;
        }

        @Override
        public DisclosureGroup parse(String record) {
            String line = normalize(record, recordLength());
            return new DisclosureGroup(
                    new DisclosureGroupId(
                            sliceTrimRight(line, 0, 10),
                            sliceTrimRight(line, 10, 2),
                            sliceInt(line, 12, 4)
                    ),
                    ZonedDecimal.parse(line.substring(16, 22), 2)
            );
        }

        @Override
        public String format(DisclosureGroup g) {
            return padRight(g.getId().getAcctGroupId(), 10)
                    + padRight(g.getId().getTranTypeCd(), 2)
                    + padZeroInt(g.getId().getTranCatCd(), 4)
                    + ZonedDecimal.format(g.getIntRate(), 6, 2)
                    + " ".repeat(28);
        }
    };

    /** CVTRA03Y (60 bytes, 52 data + 8 filler). */
    public static final CopybookCodec<TransactionType> TRANSACTION_TYPE = new CopybookCodec<>() {
        @Override
        public int recordLength() {
            return 60;
        }

        @Override
        public int dataLength() {
            return 52;
        }

        @Override
        public TransactionType parse(String record) {
            String line = normalize(record, recordLength());
            return new TransactionType(
                    sliceTrimRight(line, 0, 2),
                    sliceTrimRight(line, 2, 50)
            );
        }

        @Override
        public String format(TransactionType t) {
            return padRight(t.getTypeCd(), 2)
                    + padRight(t.getTypeDesc(), 50)
                    + " ".repeat(8);
        }
    };

    /** CVTRA04Y (60 bytes, 56 data + 4 filler). */
    public static final CopybookCodec<TransactionCategory> TRANSACTION_CATEGORY = new CopybookCodec<>() {
        @Override
        public int recordLength() {
            return 60;
        }

        @Override
        public int dataLength() {
            return 56;
        }

        @Override
        public TransactionCategory parse(String record) {
            String line = normalize(record, recordLength());
            return new TransactionCategory(
                    new TransactionCategoryId(
                            sliceTrimRight(line, 0, 2),
                            sliceInt(line, 2, 4)
                    ),
                    sliceTrimRight(line, 6, 50)
            );
        }

        @Override
        public String format(TransactionCategory c) {
            return padRight(c.getId().getTypeCd(), 2)
                    + padZeroInt(c.getId().getCatCd(), 4)
                    + padRight(c.getCatDesc(), 50)
                    + " ".repeat(4);
        }
    };

    /** CVTRA05Y / CVTRA06Y (350 bytes, 330 data + 20 filler). */
    public static final CopybookCodec<Transaction> TRANSACTION = new CopybookCodec<>() {
        @Override
        public int recordLength() {
            return 350;
        }

        @Override
        public int dataLength() {
            return 330;
        }

        @Override
        public Transaction parse(String record) {
            String line = normalize(record, recordLength());
            return new Transaction(
                    sliceTrimRight(line, 0, 16),
                    sliceTrimRight(line, 16, 2),
                    sliceInt(line, 18, 4),
                    sliceTrimRight(line, 22, 10),
                    sliceTrimRight(line, 32, 100),
                    ZonedDecimal.parse(line.substring(132, 143), 2),
                    sliceLong(line, 143, 9),
                    sliceTrimRight(line, 152, 50),
                    sliceTrimRight(line, 202, 50),
                    sliceTrimRight(line, 252, 10),
                    sliceTrimRight(line, 262, 16),
                    sliceTrimRight(line, 278, 26),
                    sliceTrimRight(line, 304, 26)
            );
        }

        @Override
        public String format(Transaction t) {
            return padRight(t.getTranId(), 16)
                    + padRight(t.getTypeCd(), 2)
                    + padZeroInt(t.getCatCd(), 4)
                    + padRight(t.getSource(), 10)
                    + padRight(t.getDescription(), 100)
                    + ZonedDecimal.format(t.getAmount(), 11, 2)
                    + padZeroLong(t.getMerchantId(), 9)
                    + padRight(t.getMerchantName(), 50)
                    + padRight(t.getMerchantCity(), 50)
                    + padRight(t.getMerchantZip(), 10)
                    + padRight(t.getCardNum(), 16)
                    + padRight(t.getOrigTs(), 26)
                    + padRight(t.getProcTs(), 26)
                    + " ".repeat(20);
        }
    };
}
