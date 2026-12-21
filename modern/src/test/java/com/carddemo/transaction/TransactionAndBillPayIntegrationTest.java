package com.carddemo.transaction;

import com.carddemo.TestcontainersConfiguration;
import com.carddemo.auth.AuthController;
import com.carddemo.auth.SignonService;
import com.carddemo.domain.Account;
import com.carddemo.repository.AccountRepository;
import com.carddemo.seed.CardDemoSeedLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class TransactionAndBillPayIntegrationTest {

    @Autowired
    private CardDemoSeedLoader seedLoader;

    @Autowired
    private SignonService signonService;

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private MockMvc mockMvc;

    private String userToken;

    @BeforeEach
    void setup() throws Exception {
        seedLoader.loadFromDataDirectory(Path.of("..", "app", "data"));
        userToken = signonService.signon("USER0001", "PASSWORD").session().sessionToken();
    }

    @Test
    void transactionListViewAddAndBillPayMatchLegacyBehavior() throws Exception {
        // List page 1 (10 of 300 seeded transactions)
        TransactionService.TransactionListPage page1 = transactionService.listTransactions(null, 1);
        assertThat(page1.transactions()).hasSize(10);
        assertThat(page1.hasNextPage()).isTrue();

        String firstTranId = page1.transactions().get(0).getTranId();
        mockMvc.perform(get("/api/transactions/" + firstTranId)
                        .header(AuthController.SESSION_HEADER, userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tranId").value(firstTranId));

        // Add transaction validates dates via CSUTLDTC
        mockMvc.perform(post("/api/transactions")
                        .header(AuthController.SESSION_HEADER, userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "acctId": 1,
                                  "typeCd": "01",
                                  "catCd": 1001,
                                  "source": "ONLINE",
                                  "description": "TEST PURCHASE",
                                  "amount": 42.50,
                                  "origDate": "2023-02-29",
                                  "procDate": "2023-03-01",
                                  "merchantId": 12345,
                                  "merchantName": "ACME",
                                  "merchantCity": "SEATTLE",
                                  "merchantZip": "98101"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Orig Date - Not a valid date..."));

        // Valid add transaction creates sequential 16-digit ID
        mockMvc.perform(post("/api/transactions")
                        .header(AuthController.SESSION_HEADER, userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "acctId": 1,
                                  "typeCd": "01",
                                  "catCd": 1001,
                                  "source": "ONLINE",
                                  "description": "TEST PURCHASE",
                                  "amount": 42.50,
                                  "origDate": "2024-02-29",
                                  "procDate": "2024-03-01",
                                  "merchantId": 12345,
                                  "merchantName": "ACME",
                                  "merchantCity": "SEATTLE",
                                  "merchantZip": "98101"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transaction.amount").value(42.50));

        // COBIL00C bill payment: preview (confirm=false) -> confirm (confirm=true) -> zero balance
        Account acctBefore = accountRepository.findById(1L).orElseThrow();
        assertThat(acctBefore.getCurrBal()).isEqualByComparingTo("194.00");

        mockMvc.perform(post("/api/billpay")
                        .header(AuthController.SESSION_HEADER, userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"acctId\":1,\"confirm\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paid").value(false))
                .andExpect(jsonPath("$.message").value(TransactionService.MSG_CONFIRM_PAYMENT));

        mockMvc.perform(post("/api/billpay")
                        .header(AuthController.SESSION_HEADER, userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"acctId\":1,\"confirm\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paid").value(true))
                .andExpect(jsonPath("$.balanceAfter").value(0))
                .andExpect(jsonPath("$.paymentTransaction.typeCd").value("02"))
                .andExpect(jsonPath("$.paymentTransaction.description").value("BILL PAYMENT - ONLINE"));

        // Second payment attempt returns "You have nothing to pay..."
        mockMvc.perform(post("/api/billpay")
                        .header(AuthController.SESSION_HEADER, userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"acctId\":1,\"confirm\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(TransactionService.MSG_NOTHING_TO_PAY));

        assertThat(accountRepository.findById(1L).orElseThrow().getCurrBal())
                .isEqualByComparingTo(BigDecimal.ZERO);
    }
}
