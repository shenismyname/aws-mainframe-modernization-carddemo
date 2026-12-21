-- Core CardDemo VSAM master, reference, and transaction tables.
-- Mirrors the 10 core VSAM KSDS files and their alternate indexes (CARDAIX, CXACAIX, TRANIDX).

CREATE TABLE user_security (
    user_id    VARCHAR(8)  PRIMARY KEY,
    first_name VARCHAR(20) NOT NULL,
    last_name  VARCHAR(20) NOT NULL,
    password   VARCHAR(8)  NOT NULL,
    user_type  VARCHAR(1)  NOT NULL
);

CREATE TABLE customers (
    cust_id             BIGINT      PRIMARY KEY,
    first_name          VARCHAR(25) NOT NULL,
    middle_name         VARCHAR(25) NOT NULL,
    last_name           VARCHAR(25) NOT NULL,
    addr_line_1         VARCHAR(50) NOT NULL,
    addr_line_2         VARCHAR(50) NOT NULL,
    addr_line_3         VARCHAR(50) NOT NULL,
    addr_state_cd       VARCHAR(2)  NOT NULL,
    addr_country_cd     VARCHAR(3)  NOT NULL,
    addr_zip            VARCHAR(10) NOT NULL,
    phone_num_1         VARCHAR(15) NOT NULL,
    phone_num_2         VARCHAR(15) NOT NULL,
    ssn                 VARCHAR(9)  NOT NULL,
    govt_issued_id      VARCHAR(20) NOT NULL,
    dob_yyyy_mm_dd      VARCHAR(10) NOT NULL,
    eft_account_id      VARCHAR(10) NOT NULL,
    pri_card_holder_ind VARCHAR(1)  NOT NULL,
    fico_credit_score   INTEGER     NOT NULL
);

CREATE TABLE accounts (
    acct_id           BIGINT         PRIMARY KEY,
    active_status     VARCHAR(1)     NOT NULL,
    curr_bal          NUMERIC(12, 2) NOT NULL,
    credit_limit      NUMERIC(12, 2) NOT NULL,
    cash_credit_limit NUMERIC(12, 2) NOT NULL,
    open_date         VARCHAR(10)    NOT NULL,
    expiration_date   VARCHAR(10)    NOT NULL,
    reissue_date      VARCHAR(10)    NOT NULL,
    curr_cyc_credit   NUMERIC(12, 2) NOT NULL,
    curr_cyc_debit    NUMERIC(12, 2) NOT NULL,
    addr_zip          VARCHAR(10)    NOT NULL,
    group_id          VARCHAR(10)    NOT NULL
);

CREATE TABLE cards (
    card_num        VARCHAR(16) PRIMARY KEY,
    acct_id         BIGINT      NOT NULL,
    cvv_cd          INTEGER     NOT NULL,
    embossed_name   VARCHAR(50) NOT NULL,
    expiration_date VARCHAR(10) NOT NULL,
    active_status   VARCHAR(1)  NOT NULL
);

CREATE INDEX idx_cards_acct_id ON cards (acct_id);

CREATE TABLE card_xref (
    card_num VARCHAR(16) PRIMARY KEY,
    cust_id  BIGINT      NOT NULL,
    acct_id  BIGINT      NOT NULL
);

CREATE INDEX idx_card_xref_acct_id ON card_xref (acct_id);
CREATE INDEX idx_card_xref_cust_id ON card_xref (cust_id);

CREATE TABLE transaction_types (
    type_cd   VARCHAR(2)  PRIMARY KEY,
    type_desc VARCHAR(50) NOT NULL
);

CREATE TABLE transaction_categories (
    type_cd  VARCHAR(2)  NOT NULL,
    cat_cd   INTEGER     NOT NULL,
    cat_desc VARCHAR(50) NOT NULL,
    PRIMARY KEY (type_cd, cat_cd)
);

CREATE TABLE disclosure_groups (
    acct_group_id VARCHAR(10)   NOT NULL,
    tran_type_cd  VARCHAR(2)    NOT NULL,
    tran_cat_cd   INTEGER       NOT NULL,
    int_rate      NUMERIC(6, 2) NOT NULL,
    PRIMARY KEY (acct_group_id, tran_type_cd, tran_cat_cd)
);

CREATE TABLE transaction_category_balances (
    acct_id BIGINT         NOT NULL,
    type_cd VARCHAR(2)     NOT NULL,
    cat_cd  INTEGER        NOT NULL,
    balance NUMERIC(11, 2) NOT NULL,
    PRIMARY KEY (acct_id, type_cd, cat_cd)
);

CREATE TABLE transactions (
    tran_id       VARCHAR(16)    PRIMARY KEY,
    type_cd       VARCHAR(2)     NOT NULL,
    cat_cd        INTEGER        NOT NULL,
    source        VARCHAR(10)    NOT NULL,
    description   VARCHAR(100)   NOT NULL,
    amount        NUMERIC(11, 2) NOT NULL,
    merchant_id   BIGINT         NOT NULL,
    merchant_name VARCHAR(50)    NOT NULL,
    merchant_city VARCHAR(50)    NOT NULL,
    merchant_zip  VARCHAR(10)    NOT NULL,
    card_num      VARCHAR(16)    NOT NULL,
    orig_ts       VARCHAR(26)    NOT NULL,
    proc_ts       VARCHAR(26)    NOT NULL
);

CREATE INDEX idx_transactions_card_num ON transactions (card_num);
CREATE INDEX idx_transactions_proc_ts  ON transactions (proc_ts);
