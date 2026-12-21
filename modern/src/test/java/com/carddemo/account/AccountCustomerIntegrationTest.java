package com.carddemo.account;

import com.carddemo.TestcontainersConfiguration;
import com.carddemo.auth.AuthController;
import com.carddemo.auth.SignonService;
import com.carddemo.seed.CardDemoSeedLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AccountCustomerIntegrationTest {

    @Autowired
    private CardDemoSeedLoader seedLoader;

    @Autowired
    private SignonService signonService;

    @Autowired
    private AccountCustomerService accountCustomerService;

    @Autowired
    private MockMvc mockMvc;

    private String userToken;

    @BeforeEach
    void setup() throws Exception {
        seedLoader.loadFromDataDirectory(Path.of("..", "app", "data"));
        userToken = signonService.signon("USER0001", "PASSWORD").session().sessionToken();
    }

    @Test
    void accountViewAndAtomicUpdateMatchCoactvwcAndCoactupc() throws Exception {
        // COACTVWC: view account 1 with linked customer & card
        mockMvc.perform(get("/api/accounts/1")
                        .header(AuthController.SESSION_HEADER, userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.acctId").value(1))
                .andExpect(jsonPath("$.customer.custId").value(1))
                .andExpect(jsonPath("$.cardNumbers").isArray());

        // COACTUPC validation: FICO out of range
        mockMvc.perform(put("/api/accounts/1")
                        .header(AuthController.SESSION_HEADER, userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ficoCreditScore\":200}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(AccountCustomerService.MSG_INVALID_FICO));

        // COACTUPC validation: future DOB rejected via CSUTLDPY
        mockMvc.perform(put("/api/accounts/1")
                        .header(AuthController.SESSION_HEADER, userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dobYyyyMmDd\":\"2099-01-01\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Date of Birth:cannot be in the future "));

        // COACTUPC validation: non-leap Feb 29 rejected via CSUTLDPY
        mockMvc.perform(put("/api/accounts/1")
                        .header(AuthController.SESSION_HEADER, userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expirationDate\":\"2025-02-29\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Expiry Date:Not a leap year.Cannot have 29 days in this month."));

        // COACTUPC atomic update of both Account and Customer
        mockMvc.perform(put("/api/accounts/1")
                        .header(AuthController.SESSION_HEADER, userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"creditLimit\":3500.00,\"ficoCreditScore\":760,\"addrZip\":\"94107\",\"firstName\":\"UPDATED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(AccountCustomerService.MSG_CHANGES_COMMITTED))
                .andExpect(jsonPath("$.view.account.creditLimit").value(3500.00))
                .andExpect(jsonPath("$.view.customer.ficoCreditScore").value(760))
                .andExpect(jsonPath("$.view.customer.firstName").value("UPDATED"));

        AccountCustomerService.AccountCustomerView reloaded =
                accountCustomerService.getAccountAndCustomer(1L).orElseThrow();
        assertThat(reloaded.account().getAddrZip()).isEqualTo("94107");
        assertThat(reloaded.customer().getAddrZip()).isEqualTo("94107");
    }
}
